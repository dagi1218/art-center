-- ART-4 / FR-COM-006: durable manual and purchase-agreement reservations.
CREATE TABLE artwork_reservations (
    id UUID PRIMARY KEY,
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE RESTRICT,
    buyer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(24) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    released_at TIMESTAMPTZ,
    release_reason VARCHAR(500),
    CONSTRAINT chk_artwork_reservation_status CHECK (status IN ('ACTIVE', 'RELEASED', 'COMPLETED'))
);

CREATE UNIQUE INDEX uq_artwork_reservations_active_artwork
    ON artwork_reservations (artwork_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_artwork_reservations_buyer_history
    ON artwork_reservations (buyer_id, created_at DESC);
CREATE INDEX idx_artwork_reservations_artwork_history
    ON artwork_reservations (artwork_id, created_at DESC);

CREATE TABLE purchase_agreements (
    id UUID PRIMARY KEY,
    reservation_id UUID NOT NULL UNIQUE REFERENCES artwork_reservations(id) ON DELETE RESTRICT,
    buyer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE RESTRICT,
    recorded_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    terms VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_purchase_agreements_buyer_history
    ON purchase_agreements (buyer_id, created_at DESC);
