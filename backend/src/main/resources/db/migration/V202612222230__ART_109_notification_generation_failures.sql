-- ART-109: Persistent notification-generation failure observability.

CREATE TABLE IF NOT EXISTS notification_generation_failures (
    id              UUID PRIMARY KEY,
    event_type      VARCHAR(80) NOT NULL,
    exception_type  VARCHAR(160) NOT NULL,
    correlation_id  VARCHAR(64),
    failed_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notification_failures_time
    ON notification_generation_failures (failed_at DESC);

CREATE INDEX IF NOT EXISTS idx_notification_failures_event_time
    ON notification_generation_failures (event_type, failed_at DESC);