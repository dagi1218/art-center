-- Separate curator authorization applications and admin invitations (ART-65, FR-GOV-001).
-- Independent from artist onboarding tables (ART-2).

CREATE TABLE IF NOT EXISTS curator_invitations (
    id              UUID PRIMARY KEY,
    token           VARCHAR(128) NOT NULL UNIQUE,
    invitee_email   VARCHAR(255) NOT NULL,
    invited_by_id   UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    note            TEXT,
    status          VARCHAR(32) NOT NULL DEFAULT 'ISSUED',
    accepted_by_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    accepted_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_curator_invitation_status
        CHECK (status IN ('ISSUED', 'ACCEPTED', 'EXPIRED', 'REVOKED'))
);

CREATE INDEX IF NOT EXISTS idx_curator_invitations_email_status
    ON curator_invitations (LOWER(invitee_email), status);

CREATE TABLE IF NOT EXISTS curator_applications (
    id                      UUID PRIMARY KEY,
    applicant_id            UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    curatorial_bio          TEXT NOT NULL,
    affiliated_institution  VARCHAR(150),
    portfolio_urls          TEXT NOT NULL DEFAULT '[]',
    invitation_token        VARCHAR(128),
    status                  VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    reviewer_id             UUID REFERENCES users(id) ON DELETE SET NULL,
    reviewer_note           TEXT,
    submitted_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_at             TIMESTAMPTZ,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_curator_app_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_curator_apps_applicant_status
    ON curator_applications (applicant_id, status);

CREATE INDEX IF NOT EXISTS idx_curator_apps_status_submitted
    ON curator_applications (status, submitted_at DESC);
