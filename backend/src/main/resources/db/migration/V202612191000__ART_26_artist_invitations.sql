-- ART-26: Artist onboarding invitations issued by administrators or curators (FR-ART-001)
CREATE TABLE IF NOT EXISTS artist_invitations (
    id              UUID PRIMARY KEY,
    token           VARCHAR(128) NOT NULL UNIQUE,
    invitee_email   VARCHAR(255) NOT NULL,
    invited_by_id   UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    note            TEXT,
    status          VARCHAR(32) NOT NULL DEFAULT 'ISSUED',
    accepted_by_id  UUID REFERENCES users(id) ON DELETE SET NULL,
    expires_at      TIMESTAMPTZ NOT NULL,
    accepted_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_artist_invitations_inviter
    ON artist_invitations (invited_by_id, created_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_artist_invitations_active_email
    ON artist_invitations (LOWER(invitee_email))
    WHERE status = 'ISSUED';
