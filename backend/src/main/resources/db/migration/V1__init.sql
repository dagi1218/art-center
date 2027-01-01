-- Baseline ArtCenter schema foundation (ART-104, ART-1, ART-99, ART-100)


CREATE TABLE IF NOT EXISTS users (
    id                  UUID PRIMARY KEY,
    email               VARCHAR(255) NOT NULL UNIQUE,
    phone_number        VARCHAR(32) UNIQUE,
    password_hash       VARCHAR(255),
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    account_status      VARCHAR(32) NOT NULL DEFAULT 'PENDING_VERIFICATION',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS user_roles (
    id                  UUID PRIMARY KEY,
    user_id             UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_type           VARCHAR(40) NOT NULL,
    authorization_state VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    granted_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, role_type)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id                  UUID PRIMARY KEY,
    actor_id            UUID,
    action              VARCHAR(100) NOT NULL,
    target_type         VARCHAR(64) NOT NULL,
    target_id           VARCHAR(128) NOT NULL,
    previous_state      TEXT,
    new_state           TEXT,
    reason              TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_audit_logs_target ON audit_logs (target_type, target_id);
CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at ON audit_logs (created_at DESC);

CREATE TABLE IF NOT EXISTS idempotency_keys (
    id                  UUID PRIMARY KEY,
    idempotency_key     VARCHAR(128) NOT NULL,
    actor_id            UUID,
    operation           VARCHAR(80) NOT NULL,
    response_status     INTEGER,
    response_body       TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (idempotency_key, operation)
);
