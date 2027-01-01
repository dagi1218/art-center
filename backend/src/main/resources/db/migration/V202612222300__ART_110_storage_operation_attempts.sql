-- ART-110: Persistent storage operation observability.

CREATE TABLE IF NOT EXISTS storage_operation_attempts (
    id              UUID PRIMARY KEY,
    operation       VARCHAR(16) NOT NULL,
    provider        VARCHAR(32) NOT NULL,
    successful      BOOLEAN NOT NULL,
    failure_code    VARCHAR(80),
    correlation_id  VARCHAR(64),
    attempted_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_storage_operation CHECK (
        operation IN ('UPLOAD', 'READ', 'DELETE')
    ),

    CONSTRAINT chk_storage_operation_outcome CHECK (
        (successful = TRUE AND failure_code IS NULL)
        OR
        (successful = FALSE AND failure_code IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_storage_attempts_failures
    ON storage_operation_attempts (attempted_at DESC)
    WHERE successful = FALSE;

CREATE INDEX IF NOT EXISTS idx_storage_attempts_operation_time
    ON storage_operation_attempts (operation, attempted_at DESC);