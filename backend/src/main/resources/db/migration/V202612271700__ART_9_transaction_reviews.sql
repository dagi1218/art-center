CREATE TABLE transaction_reviews (
    id UUID PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES commercial_transactions(id) ON DELETE RESTRICT,
    reviewer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reviewee_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    rating INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_transaction_reviews_reviewer UNIQUE (transaction_id, reviewer_id),
    CONSTRAINT chk_transaction_review_participants CHECK (reviewer_id <> reviewee_id)
);
CREATE INDEX idx_transaction_reviews_reviewee ON transaction_reviews(reviewee_id, created_at DESC);
