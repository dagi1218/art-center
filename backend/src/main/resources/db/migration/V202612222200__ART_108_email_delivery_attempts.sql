-- ART-108: Persistent outbound email delivery observability.

CREATE TABLE IF NOT EXISTS email_delivery_attempts (
    id              UUID PRIMARY KEY,
    category        VARCHAR(32) NOT NULL,
    provider        VARCHAR(32) NOT NULL,
    delivered       BOOLEAN NOT NULL,
    failure_code    VARCHAR(80),
    correlation_id  VARCHAR(64),
    attempted_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_email_delivery_category CHECK (
        category IN ('VERIFICATION', 'PASSWORD_RESET', 'NOTIFICATION', 'ONBOARDING')
    ),

    CONSTRAINT chk_email_delivery_outcome CHECK (
        (delivered = TRUE AND failure_code IS NULL)
        OR
        (delivered = FALSE AND failure_code IS NOT NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_email_delivery_attempts_failures
    ON email_delivery_attempts (attempted_at DESC)
    WHERE delivered = FALSE;

CREATE INDEX IF NOT EXISTS idx_email_delivery_attempts_category_time
    ON email_delivery_attempts (category, attempted_at DESC);