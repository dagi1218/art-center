CREATE TABLE moderation_appeals (
    id UUID PRIMARY KEY,
    enforcement_id UUID NOT NULL REFERENCES moderation_enforcements(id) ON DELETE RESTRICT,
    appellant_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    explanation VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewer_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    reviewer_reason VARCHAR(1000),
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT chk_moderation_appeal_status
        CHECK (status IN ('PENDING', 'UPHELD', 'OVERTURNED')),
    CONSTRAINT chk_moderation_appeal_explanation
        CHECK (LENGTH(TRIM(explanation)) BETWEEN 1 AND 2000),
    CONSTRAINT chk_moderation_appeal_decision
        CHECK (
            (status = 'PENDING' AND reviewer_id IS NULL AND reviewer_reason IS NULL AND reviewed_at IS NULL)
            OR
            (status IN ('UPHELD', 'OVERTURNED') AND reviewer_id IS NOT NULL
                AND reviewer_reason IS NOT NULL AND reviewed_at IS NOT NULL)
        )
);

ALTER TABLE moderation_enforcements
    DROP CONSTRAINT chk_moderation_enforcement_action;
ALTER TABLE moderation_enforcements
    ADD CONSTRAINT chk_moderation_enforcement_action
        CHECK (action IN (
            'RESTRICT_ARTWORK', 'HIDE_MESSAGE', 'HIDE_REVIEW',
            'SUSPEND_ACCOUNT', 'CANCEL_AUCTION'
        ));

ALTER TABLE artworks
    ADD COLUMN moderation_visibility_before_restriction VARCHAR(32);

ALTER TABLE auctions
    ADD COLUMN moderation_status_before_cancellation VARCHAR(32);
ALTER TABLE auctions
    ADD COLUMN moderation_artwork_status_before_cancellation VARCHAR(32);

CREATE INDEX idx_moderation_appeals_appellant
    ON moderation_appeals(appellant_id, submitted_at DESC);
CREATE INDEX idx_moderation_appeals_status
    ON moderation_appeals(status, submitted_at ASC);
CREATE UNIQUE INDEX uq_moderation_appeals_pending_enforcement
    ON moderation_appeals(enforcement_id) WHERE status = 'PENDING';