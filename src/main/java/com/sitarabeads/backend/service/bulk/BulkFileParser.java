package com.sitarabeads.backend.service.bulk;

import com.sitarabeads.backend.exception.BadRequestException;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.StreamSupport;

/**
 * Streams CSV / XLSX rows without loading the whole file into memory.
 * Header columns (case-insensitive): name, email, password, roles (optional).
 */
@Component
public class BulkFileParser {

    public void parse(Path file, String originalFilename, Consumer<ImportRow> consumer) {
        String lower = originalFilename == null ? "" : originalFilename.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".csv") || lower.endsWith(".txt")) {
                parseCsv(file, consumer);
            } else if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
                parseExcel(file, consumer);
            } else {
                throw new BadRequestException("Unsupported file type. Upload .csv or .xlsx");
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Failed to parse file: " + e.getMessage());
        }
    }

    private void parseCsv(Path file, Consumer<ImportRow> consumer) throws Exception {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .setIgnoreHeaderCase(true)
                .build();

        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
             CSVParser parser = new CSVParser(reader, format)) {

            Map<String, Integer> headerMap = new HashMap<>();
            parser.getHeaderMap().forEach((k, v) ->
                    headerMap.put(k.trim().toLowerCase(Locale.ROOT), v));
            requireColumns(headerMap, "name", "email", "password");

            long rowNum = 1;
            for (CSVRecord record : parser) {
                rowNum++;
                if (isBlankRecord(record)) {
                    continue;
                }
                consumer.accept(ImportRow.builder()
                        .rowNumber(rowNum)
                        .name(named(record, "name"))
                        .email(named(record, "email"))
                        .password(named(record, "password"))
                        .roles(named(record, "roles"))
                        .build());
            }
        }
    }

    private void parseExcel(Path file, Consumer<ImportRow> consumer) throws Exception {
        try (InputStream in = Files.newInputStream(file);
             Workbook workbook = new XSSFWorkbook(in)) {

            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null) {
                throw new BadRequestException("Excel file has no sheets");
            }

            Iterator<Row> rows = sheet.iterator();
            if (!rows.hasNext()) {
                throw new BadRequestException("Excel sheet is empty");
            }

            Row headerRow = rows.next();
            Map<String, Integer> header = new HashMap<>();
            DataFormatter formatter = new DataFormatter();
            for (Cell cell : headerRow) {
                String val = formatter.formatCellValue(cell);
                if (val != null && !val.isBlank()) {
                    header.put(val.trim().toLowerCase(Locale.ROOT), cell.getColumnIndex());
                }
            }
            requireColumns(header, "name", "email", "password");

            while (rows.hasNext()) {
                Row row = rows.next();
                if (isEmptyRow(row, formatter)) {
                    continue;
                }
                long rowNum = row.getRowNum() + 1L;
                consumer.accept(ImportRow.builder()
                        .rowNumber(rowNum)
                        .name(cellAt(row, header, "name", formatter))
                        .email(cellAt(row, header, "email", formatter))
                        .password(cellAt(row, header, "password", formatter))
                        .roles(cellAt(row, header, "roles", formatter))
                        .build());
            }
        }
    }

    private void requireColumns(Map<String, Integer> header, String... required) {
        for (String col : required) {
            if (!header.containsKey(col)) {
                throw new BadRequestException("Missing required column: " + col
                        + ". Expected headers: name, email, password [, roles]");
            }
        }
    }

    private String named(CSVRecord record, String col) {
        try {
            if (record.isMapped(col)) {
                return blankToNull(record.get(col));
            }
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }

    private String cellAt(Row row, Map<String, Integer> header, String col, DataFormatter formatter) {
        Integer idx = header.get(col);
        if (idx == null) {
            return null;
        }
        Cell cell = row.getCell(idx, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
        if (cell == null) {
            return null;
        }
        return blankToNull(formatter.formatCellValue(cell));
    }

    private boolean isBlankRecord(CSVRecord record) {
        return StreamSupport.stream(record.spliterator(), false)
                .allMatch(s -> s == null || s.isBlank());
    }

    private boolean isEmptyRow(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }
        for (Cell cell : row) {
            if (cell != null && cell.getCellType() != CellType.BLANK
                    && !formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
