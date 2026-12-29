package com.sitarabeads.backend.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "bulk_import_jobs",
        indexes = {
                @Index(name = "idx_bulk_import_jobs_status", columnList = "status"),
                @Index(name = "idx_bulk_import_jobs_created_by", columnList = "created_by")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BulkImportJob extends BaseEntity {

    @Id
    @Column(columnDefinition = "uuid")
    private UUID id;

    @Column(name = "original_filename", nullable = false, length = 512)
    private String originalFilename;

    @Column(name = "content_type", length = 128)
    private String contentType;

    @Column(name = "storage_path", nullable = false, length = 1024)
    private String storagePath;

    @Column(name = "result_path", length = 1024)
    private String resultPath;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private BulkImportStatus status;

    @Column(name = "total_rows", nullable = false)
    @Builder.Default
    private long totalRows = 0;

    @Column(name = "processed_rows", nullable = false)
    @Builder.Default
    private long processedRows = 0;

    @Column(name = "success_rows", nullable = false)
    @Builder.Default
    private long successRows = 0;

    @Column(name = "failed_rows", nullable = false)
    @Builder.Default
    private long failedRows = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (status == null) {
            status = BulkImportStatus.PENDING;
        }
    }
}
