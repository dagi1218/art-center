CREATE TABLE moderation_enforcements (
    id UUID PRIMARY KEY,
    report_id UUID NOT NULL
        REFERENCES reports(id) ON DELETE RESTRICT,
    moderator_id UUID NOT NULL
        REFERENCES users(id) ON DELETE RESTRICT,
    action VARCHAR(40) NOT NULL,
    target_type VARCHAR(40) NOT NULL,
    target_id UUID NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_moderation_enforcement_action
        CHECK (action IN (
            'RESTRICT_ARTWORK',
            'HIDE_MESSAGE',
            'SUSPEND_ACCOUNT',
            'CANCEL_AUCTION'
        )),

    CONSTRAINT chk_moderation_enforcement_reason
        CHECK (LENGTH(TRIM(reason)) BETWEEN 1 AND 1000)
);

CREATE INDEX idx_moderation_enforcements_report
    ON moderation_enforcements(report_id, created_at);

CREATE INDEX idx_moderation_enforcements_target
    ON moderation_enforcements(target_type, target_id);