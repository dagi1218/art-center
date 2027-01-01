ALTER TABLE users
    ADD COLUMN deactivated_at TIMESTAMPTZ,
    ADD COLUMN suspended_at TIMESTAMPTZ,
    ADD COLUMN suspended_by UUID REFERENCES users(id),
    ADD COLUMN suspension_reason VARCHAR(1000);

CREATE TABLE account_lifecycle_events (
    id               UUID PRIMARY KEY,
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    previous_status  VARCHAR(32) NOT NULL,
    new_status       VARCHAR(32) NOT NULL,
    actor_id         UUID,
    reason           TEXT,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_account_lifecycle_events_user_created
    ON account_lifecycle_events (user_id, created_at DESC);
