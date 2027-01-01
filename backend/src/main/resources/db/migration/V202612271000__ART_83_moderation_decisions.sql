ALTER TABLE reports
    ADD COLUMN decision_moderator_id UUID
        REFERENCES users(id) ON DELETE RESTRICT,
    ADD COLUMN decision_action VARCHAR(40),
    ADD COLUMN decision_reason VARCHAR(1000),
    ADD COLUMN decided_at TIMESTAMPTZ;

ALTER TABLE reports
    ADD CONSTRAINT chk_report_decision_action
        CHECK (
            decision_action IS NULL
            OR decision_action IN (
                'NO_ACTION',
                'RESTRICT_ARTWORK',
                'HIDE_MESSAGE',
                'SUSPEND_ACCOUNT',
                'CANCEL_AUCTION'
            )
        );

ALTER TABLE reports
    ADD CONSTRAINT chk_report_decision_fields
        CHECK (
            (
                decision_moderator_id IS NULL
                AND decision_action IS NULL
                AND decision_reason IS NULL
                AND decided_at IS NULL
            )
            OR
            (
                decision_moderator_id IS NOT NULL
                AND decision_action IS NOT NULL
                AND decision_reason IS NOT NULL
                AND LENGTH(TRIM(decision_reason)) BETWEEN 1 AND 1000
                AND decided_at IS NOT NULL
            )
        );

ALTER TABLE reports
    ADD CONSTRAINT chk_final_report_has_decision
        CHECK (
            status NOT IN ('RESOLVED', 'DISMISSED')
            OR decision_moderator_id IS NOT NULL
        );