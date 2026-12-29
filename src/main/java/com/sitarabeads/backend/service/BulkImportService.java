package com.sitarabeads.backend.service;

import com.sitarabeads.backend.dto.BulkImportJobResponse;
import com.sitarabeads.backend.entity.BulkImportJob;
import com.sitarabeads.backend.entity.BulkImportStatus;
import com.sitarabeads.backend.exception.BadRequestException;
import com.sitarabeads.backend.exception.ResourceNotFoundException;
import com.sitarabeads.backend.repository.BulkImportJobRepository;
import com.sitarabeads.backend.service.bulk.BulkImportProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BulkImportService {

    private static final Set<String> ALLOWED_EXT = Set.of(".csv", ".txt", ".xlsx", ".xls");
    private static final long MAX_BYTES = 500L * 1024 * 1024; // 500 MB

    private final BulkImportJobRepository jobRepository;
    private final BulkImportProcessor processor;

    @Value("${app.bulk-import.storage-dir:./data/bulk-import}")
    private String storageDir;

    /**
     * Saves the upload + job row, then starts async processing only AFTER the DB commit
     * so the worker can see the job (avoids stuck PENDING).
     */
    @Transactional
    public BulkImportJobResponse startImport(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File is required");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("File exceeds 500 MB limit");
        }

        String original = file.getOriginalFilename() == null ? "upload.bin" : file.getOriginalFilename();
        String lower = original.toLowerCase(Locale.ROOT);
        boolean allowed = ALLOWED_EXT.stream().anyMatch(lower::endsWith);
        if (!allowed) {
            throw new BadRequestException("Only .csv and .xlsx files are supported");
        }

        try {
            Path dir = Path.of(storageDir).toAbsolutePath().normalize();
            Files.createDirectories(dir);

            UUID jobId = UUID.randomUUID();
            String safeName = original.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path stored = dir.resolve(jobId + "_" + safeName);
            file.transferTo(stored);

            BulkImportJob job = BulkImportJob.builder()
                    .id(jobId)
                    .originalFilename(original)
                    .contentType(file.getContentType())
                    .storagePath(stored.toAbsolutePath().toString())
                    .status(BulkImportStatus.PENDING)
                    .build();
            job = jobRepository.saveAndFlush(job);

            // Critical: only start worker after this transaction commits
            final UUID id = job.getId();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        log.info("Starting bulk import worker for job {}", id);
                        processor.processAsync(id);
                    }
                });
            } else {
                // No transaction (shouldn't happen) — start immediately
                processor.processAsync(id);
            }

            log.info("Queued bulk import job {} file={}", job.getId(), original);
            return BulkImportJobResponse.from(job);
        } catch (IOException e) {
            throw new BadRequestException("Failed to store upload: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public BulkImportJobResponse getStatus(UUID jobId) {
        BulkImportJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Import job not found: " + jobId));
        return BulkImportJobResponse.from(job);
    }

    @Transactional(readOnly = true)
    public Resource getResultFile(UUID jobId) {
        BulkImportJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Import job not found: " + jobId));

        if (job.getResultPath() == null) {
            throw new BadRequestException("Result file not ready yet. Status=" + job.getStatus());
        }
        Path path = Path.of(job.getResultPath());
        if (!Files.exists(path)) {
            throw new ResourceNotFoundException("Result file missing on disk for job " + jobId);
        }
        return new FileSystemResource(path);
    }

    public String resultFilename(UUID jobId) {
        BulkImportJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Import job not found: " + jobId));
        String base = job.getOriginalFilename() == null ? "import" : job.getOriginalFilename();
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        return base + "_result.csv";
    }
}
