ALTER TABLE idempotency_keys
    ADD COLUMN request_hash VARCHAR(64),
    ADD COLUMN processing_status VARCHAR(20)
        NOT NULL DEFAULT 'COMPLETED',
    ADD COLUMN completed_at TIMESTAMPTZ;

ALTER TABLE idempotency_keys
    ADD CONSTRAINT chk_idempotency_processing_status
    CHECK (processing_status IN ('PROCESSING', 'COMPLETED'));
