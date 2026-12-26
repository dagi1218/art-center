-- ART-93: Per-category notification channels and durable notification email delivery.
CREATE TABLE notification_preferences (
    id          UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category    VARCHAR(32) NOT NULL,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled  BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_notification_preferences_category CHECK (
        category IN (
            'MESSAGES',
            'TRANSACTIONS',
            'AUCTIONS',
            'EXHIBITIONS',
            'FOLLOWED_ACCOUNTS',
            'MODERATION',
            'SECURITY'
        )
    ),
    CONSTRAINT uq_notification_preferences_recipient_category
        UNIQUE (recipient_id, category)
);

CREATE TABLE notification_email_deliveries (
    id              UUID PRIMARY KEY,
    notification_id UUID NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    recipient_id    UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status          VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempt_count   INTEGER NOT NULL DEFAULT 0,
    failure_code    VARCHAR(80),
    retryable       BOOLEAN NOT NULL DEFAULT FALSE,
    next_attempt_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at    TIMESTAMPTZ,
    CONSTRAINT chk_notification_email_delivery_status CHECK (
        status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED')
    ),
    CONSTRAINT uq_notification_email_delivery_notification UNIQUE (notification_id)
);

CREATE TABLE notification_email_attempts (
    id           UUID PRIMARY KEY,
    delivery_id  UUID NOT NULL REFERENCES notification_email_deliveries(id) ON DELETE CASCADE,
    provider     VARCHAR(32) NOT NULL,
    delivered    BOOLEAN NOT NULL,
    retryable    BOOLEAN NOT NULL DEFAULT FALSE,
    failure_code VARCHAR(80),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_notification_email_attempt_outcome CHECK (
        (delivered = TRUE AND failure_code IS NULL)
        OR
        (delivered = FALSE AND failure_code IS NOT NULL)
    )
);

CREATE INDEX idx_notification_email_deliveries_due
    ON notification_email_deliveries (next_attempt_at, created_at)
    WHERE status = 'PENDING';

CREATE INDEX idx_notification_email_attempts_delivery_time
    ON notification_email_attempts (delivery_id, attempted_at);
