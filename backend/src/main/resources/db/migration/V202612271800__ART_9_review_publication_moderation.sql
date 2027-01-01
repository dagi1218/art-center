ALTER TABLE transaction_reviews
    ADD COLUMN visibility_status VARCHAR(24) NOT NULL DEFAULT 'PUBLISHED',
    ADD COLUMN published_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN hidden_at TIMESTAMPTZ;

ALTER TABLE transaction_reviews
    ADD CONSTRAINT chk_transaction_review_visibility
    CHECK (visibility_status IN ('PUBLISHED', 'HIDDEN'));

CREATE INDEX idx_transaction_reviews_visible_reviewee
    ON transaction_reviews(reviewee_id, created_at DESC)
    WHERE visibility_status = 'PUBLISHED';
