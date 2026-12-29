-- Preserve prior auction/bid rows, but allow a new listing after a rejected or
-- cancelled auction. A listing reserves an artwork while pending review through
-- active; closed auctions remain immutable history and sales are guarded by the
-- artwork's commercial status and offer/reservation records.
ALTER TABLE auctions
    DROP CONSTRAINT IF EXISTS auctions_artwork_id_key;

ALTER TABLE auctions
    ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cancelled_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS cancellation_reason VARCHAR(500);

UPDATE auctions
SET cancelled_at = COALESCE(closed_at, updated_at, NOW()),
    cancellation_reason = 'Legacy auction cancellation.'
WHERE status = 'CANCELLED'
  AND cancellation_reason IS NULL;

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_cancellation_metadata CHECK (
        (status <> 'CANCELLED' AND cancelled_at IS NULL AND cancelled_by IS NULL AND cancellation_reason IS NULL)
        OR
        (status = 'CANCELLED' AND cancelled_at IS NOT NULL AND cancellation_reason IS NOT NULL)
    );

CREATE UNIQUE INDEX IF NOT EXISTS uq_auctions_artwork_current_commitment
    ON auctions (artwork_id)
    WHERE status IN ('PENDING_REVIEW', 'APPROVED', 'SCHEDULED', 'ACTIVE');

CREATE INDEX IF NOT EXISTS idx_auctions_artwork_history
    ON auctions (artwork_id, created_at DESC);
