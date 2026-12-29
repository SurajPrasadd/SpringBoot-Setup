CREATE TABLE bulk_import_jobs (
    id              UUID PRIMARY KEY,
    original_filename VARCHAR(512) NOT NULL,
    content_type    VARCHAR(128),
    storage_path    VARCHAR(1024) NOT NULL,
    result_path     VARCHAR(1024),
    status          VARCHAR(32)  NOT NULL,
    total_rows      BIGINT       NOT NULL DEFAULT 0,
    processed_rows  BIGINT       NOT NULL DEFAULT 0,
    success_rows    BIGINT       NOT NULL DEFAULT 0,
    failed_rows     BIGINT       NOT NULL DEFAULT 0,
    error_message   TEXT,
    started_at      TIMESTAMPTZ,
    completed_at    TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_by      INTEGER      REFERENCES users (id),
    updated_at      TIMESTAMPTZ,
    updated_by      INTEGER      REFERENCES users (id)
);

CREATE INDEX idx_bulk_import_jobs_status ON bulk_import_jobs (status);
CREATE INDEX idx_bulk_import_jobs_created_by ON bulk_import_jobs (created_by);
