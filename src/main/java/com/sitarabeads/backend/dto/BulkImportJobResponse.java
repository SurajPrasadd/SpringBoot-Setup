package com.sitarabeads.backend.dto;

import com.sitarabeads.backend.entity.BulkImportJob;
import com.sitarabeads.backend.entity.BulkImportStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class BulkImportJobResponse {

    private UUID jobId;
    private String originalFilename;
    private BulkImportStatus status;
    private long totalRows;
    private long processedRows;
    private long successRows;
    private long failedRows;
    private Double progressPercent;
    private String errorMessage;
    private boolean resultAvailable;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;

    public static BulkImportJobResponse from(BulkImportJob job) {
        double progress = 0;
        if (job.getTotalRows() > 0) {
            progress = (job.getProcessedRows() * 100.0) / job.getTotalRows();
        } else if (job.getStatus() == BulkImportStatus.COMPLETED) {
            progress = 100;
        }
        return BulkImportJobResponse.builder()
                .jobId(job.getId())
                .originalFilename(job.getOriginalFilename())
                .status(job.getStatus())
                .totalRows(job.getTotalRows())
                .processedRows(job.getProcessedRows())
                .successRows(job.getSuccessRows())
                .failedRows(job.getFailedRows())
                .progressPercent(Math.round(progress * 100.0) / 100.0)
                .errorMessage(job.getErrorMessage())
                .resultAvailable(job.getResultPath() != null
                        && (job.getStatus() == BulkImportStatus.COMPLETED
                        || job.getStatus() == BulkImportStatus.FAILED))
                .startedAt(job.getStartedAt())
                .completedAt(job.getCompletedAt())
                .createdAt(job.getCreatedAt())
                .build();
    }
}
