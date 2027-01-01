-- ART-25: Artist authorization application records (FR-ART-001)
CREATE TABLE IF NOT EXISTS artist_applications (
    id                      UUID PRIMARY KEY,
    applicant_id            UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    display_name            VARCHAR(120) NOT NULL,
    location                VARCHAR(120),
    primary_medium          VARCHAR(80) NOT NULL,
    website_url             VARCHAR(500),
    portfolio_urls          TEXT NOT NULL,
    statement               TEXT NOT NULL,
    declarations_confirmed  BOOLEAN NOT NULL DEFAULT FALSE,
    invitation_token        VARCHAR(128),
    status                  VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    reviewer_id             UUID,
    reviewer_note           TEXT,
    submitted_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_at             TIMESTAMPTZ,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_artist_applications_applicant
    ON artist_applications (applicant_id, submitted_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_artist_applications_pending_applicant
    ON artist_applications (applicant_id)
    WHERE status = 'PENDING';
