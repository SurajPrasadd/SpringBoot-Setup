package com.sitarabeads.backend.controller;

import com.sitarabeads.backend.dto.ApiResponse;
import com.sitarabeads.backend.dto.BulkImportJobResponse;
import com.sitarabeads.backend.service.BulkImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bulk-import")
@RequiredArgsConstructor
public class BulkImportController {

    private final BulkImportService bulkImportService;

    /**
     * POST /api/v1/bulk-import/users
     * multipart/form-data field name: {@code file}
     * Accepts .csv or .xlsx with columns: name, email, password [, roles]
     * Returns jobId immediately; processing runs in background.
     */
    @PostMapping(value = "/users", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<ApiResponse<BulkImportJobResponse>> upload(
            @RequestPart("file") MultipartFile file
    ) {
        BulkImportJobResponse job = bulkImportService.startImport(file);
        return ResponseEntity.accepted().body(ApiResponse.success("Import queued", job));
    }

    /**
     * GET /api/v1/bulk-import/users/{jobId}/status
     */
    @GetMapping("/users/{jobId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<ApiResponse<BulkImportJobResponse>> status(@PathVariable UUID jobId) {
        return ResponseEntity.ok(ApiResponse.success(bulkImportService.getStatus(jobId)));
    }

    /**
     * GET /api/v1/bulk-import/users/{jobId}/result
     * Downloads CSV with columns: row, name, email, status (PASS/FAIL), message
     */
    @GetMapping("/users/{jobId}/result")
    @PreAuthorize("hasAnyRole('ADMIN', 'USER')")
    public ResponseEntity<Resource> downloadResult(@PathVariable UUID jobId) {
        Resource resource = bulkImportService.getResultFile(jobId);
        String filename = bulkImportService.resultFilename(jobId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(resource);
    }
}
