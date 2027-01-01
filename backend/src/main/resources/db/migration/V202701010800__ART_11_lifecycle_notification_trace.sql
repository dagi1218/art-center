ALTER TABLE notifications
    ADD COLUMN entity_id VARCHAR(128),
    ADD COLUMN correlation_id VARCHAR(128),
    ADD COLUMN template_version VARCHAR(32) NOT NULL DEFAULT '1',
    ADD COLUMN mandatory BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE notification_preferences
    ADD COLUMN sms_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN push_enabled BOOLEAN NOT NULL DEFAULT TRUE;

CREATE TABLE notification_dispatch_audits (
    id UUID PRIMARY KEY,
    notification_id UUID NOT NULL UNIQUE REFERENCES notifications(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_event_type VARCHAR(80) NOT NULL,
    source_event_id VARCHAR(128) NOT NULL,
    entity_id VARCHAR(128),
    correlation_id VARCHAR(128),
    template_version VARCHAR(32) NOT NULL,
    mandatory BOOLEAN NOT NULL DEFAULT FALSE,
    dispatched_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notification_dispatch_audits_source
    ON notification_dispatch_audits (source_event_type, source_event_id);
