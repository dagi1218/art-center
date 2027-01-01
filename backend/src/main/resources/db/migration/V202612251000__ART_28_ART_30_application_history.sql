-- Immutable decision and lifecycle history for artist applications (ART-28, ART-29, ART-30).
-- artist_applications rows are intentionally retained without automatic expiration.

CREATE TABLE IF NOT EXISTS artist_application_history (
    id              UUID PRIMARY KEY,
    application_id  UUID NOT NULL REFERENCES artist_applications(id) ON DELETE CASCADE,
    actor_id        UUID,
    action          VARCHAR(40) NOT NULL,
    previous_status VARCHAR(32),
    new_status      VARCHAR(32) NOT NULL,
    note            TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_artist_app_history_action
        CHECK (action IN ('SUBMITTED', 'UPDATED', 'APPROVED', 'REJECTED', 'RESUBMITTED'))
);

CREATE INDEX IF NOT EXISTS idx_artist_app_history_app_created
    ON artist_application_history (application_id, created_at ASC);
