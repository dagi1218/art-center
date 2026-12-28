-- Personal-data access, export, deletion, and anonymization requests (ART-22, ART-97).
-- user_id is intentionally not a foreign key so the request record can survive account deletion.

CREATE TABLE privacy_requests (
    id                UUID PRIMARY KEY,
    user_id           UUID NOT NULL,
    request_type      VARCHAR(32) NOT NULL,
    status            VARCHAR(32) NOT NULL,
    outcome           TEXT,
    retained_records  TEXT,
    export_payload    TEXT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at      TIMESTAMPTZ
);

CREATE INDEX idx_privacy_requests_user_created
    ON privacy_requests (user_id, created_at DESC);
