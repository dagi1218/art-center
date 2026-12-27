-- ART-4 / FR-COM-007..008: self-reported commercial completion, no platform funds.
CREATE TABLE commercial_transactions (
    id UUID PRIMARY KEY,
    source_type VARCHAR(24) NOT NULL,
    source_id UUID NOT NULL,
    buyer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    artist_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    artwork_id UUID REFERENCES artworks(id) ON DELETE RESTRICT,
    commission_id UUID REFERENCES commission_requests(id) ON DELETE RESTRICT,
    terms VARCHAR(1000) NOT NULL,
    payment_amount_etb NUMERIC(14,2),
    payment_method VARCHAR(80),
    payment_reference VARCHAR(200),
    status VARCHAR(32) NOT NULL DEFAULT 'AWAITING_CONFIRMATION',
    buyer_confirmed_at TIMESTAMPTZ,
    artist_confirmed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_commercial_transaction_source CHECK (source_type IN ('DIRECT_SALE','COMMISSION')),
    CONSTRAINT chk_commercial_transaction_status CHECK (status IN ('AWAITING_CONFIRMATION','COMPLETED')),
    CONSTRAINT chk_commercial_transaction_subject CHECK (
        (source_type='DIRECT_SALE' AND artwork_id IS NOT NULL AND commission_id IS NULL) OR
        (source_type='COMMISSION' AND commission_id IS NOT NULL AND artwork_id IS NULL)
    ),
    CONSTRAINT chk_commercial_transaction_completion CHECK (
        (status='AWAITING_CONFIRMATION' AND completed_at IS NULL) OR
        (status='COMPLETED' AND buyer_confirmed_at IS NOT NULL AND artist_confirmed_at IS NOT NULL AND completed_at IS NOT NULL)
    )
);
CREATE UNIQUE INDEX uq_commercial_transaction_source ON commercial_transactions(source_type, source_id);
CREATE INDEX idx_commercial_transactions_buyer ON commercial_transactions(buyer_id, created_at DESC);
CREATE INDEX idx_commercial_transactions_artist ON commercial_transactions(artist_id, created_at DESC);
