-- ART-67: Institutional profile records & creator/representative tracking (FR-GOV-003)
CREATE TABLE IF NOT EXISTS institutions (
    id                  UUID PRIMARY KEY,
    name                VARCHAR(150) NOT NULL,
    institution_type    VARCHAR(40) NOT NULL DEFAULT 'GALLERY',
    location            VARCHAR(150) NOT NULL,
    description         VARCHAR(2000) NOT NULL,
    website_url         VARCHAR(500),
    verification_status VARCHAR(32) NOT NULL DEFAULT 'UNVERIFIED',
    created_by_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_institutions_verification_status
        CHECK (verification_status IN ('UNVERIFIED', 'PENDING', 'VERIFIED', 'REVOKED')),
    CONSTRAINT chk_institutions_type
        CHECK (institution_type IN ('GALLERY', 'MUSEUM', 'ART_SPACE', 'FOUNDATION', 'CULTURAL_CENTER'))
);

CREATE INDEX IF NOT EXISTS idx_institutions_verification_created
    ON institutions (verification_status, created_at DESC);

CREATE TABLE IF NOT EXISTS institution_representatives (
    id                  UUID PRIMARY KEY,
    institution_id      UUID NOT NULL REFERENCES institutions(id) ON DELETE CASCADE,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission_scope    VARCHAR(32) NOT NULL DEFAULT 'MANAGER',
    status              VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    assigned_by_id      UUID REFERENCES users(id),
    assigned_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_institution_rep UNIQUE (institution_id, user_id),
    CONSTRAINT chk_institution_rep_scope
        CHECK (permission_scope IN ('MANAGER', 'CURATOR_DELEGATE', 'VIEWER')),
    CONSTRAINT chk_institution_rep_status
        CHECK (status IN ('ACTIVE', 'REVOKED'))
);

CREATE INDEX IF NOT EXISTS idx_institution_reps_user_status
    ON institution_representatives (user_id, status);
