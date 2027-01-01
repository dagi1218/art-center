-- FR-COM-003: Buyer commission request creation.
CREATE TABLE IF NOT EXISTS commission_requests (
    id UUID PRIMARY KEY,
    buyer_id UUID NOT NULL REFERENCES users(id),
    artist_id UUID NOT NULL REFERENCES users(id),
    brief VARCHAR(2000) NOT NULL,
    budget_etb NUMERIC(14, 2) NOT NULL,
    target_date DATE,
    status VARCHAR(24) NOT NULL DEFAULT 'REQUESTED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_commission_budget CHECK (budget_etb >= 100.00),
    CONSTRAINT chk_commission_status CHECK (
        status IN ('REQUESTED', 'PROPOSED', 'AGREED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')
    ),
    CONSTRAINT chk_commission_different_participants CHECK (buyer_id <> artist_id)
);

CREATE INDEX IF NOT EXISTS idx_commission_requests_buyer
    ON commission_requests (buyer_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_commission_requests_artist
    ON commission_requests (artist_id, created_at DESC);