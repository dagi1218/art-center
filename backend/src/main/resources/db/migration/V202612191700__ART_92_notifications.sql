-- ART-92: Event-based persistent notifications foundation (FR-NOT-001, FR-NOT-004)
CREATE TABLE IF NOT EXISTS notifications (
    id                 UUID PRIMARY KEY,
    recipient_id       UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category           VARCHAR(32) NOT NULL,
    title              VARCHAR(160) NOT NULL,
    body               VARCHAR(1000),
    source_event_type  VARCHAR(80) NOT NULL,
    source_event_id    VARCHAR(128) NOT NULL,
    is_read            BOOLEAN NOT NULL DEFAULT FALSE,
    is_archived        BOOLEAN NOT NULL DEFAULT FALSE,
    read_at            TIMESTAMPTZ,
    deleted_at         TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_notifications_category CHECK (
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
    CONSTRAINT uq_notifications_recipient_source
        UNIQUE (recipient_id, source_event_type, source_event_id)
);

CREATE INDEX IF NOT EXISTS idx_notifications_recipient_inbox
    ON notifications (recipient_id, is_archived, is_read, created_at DESC);
