ALTER TABLE auctions
    ADD COLUMN outcome VARCHAR(32),
    ADD COLUMN winner_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    ADD COLUMN winning_bid_id UUID REFERENCES auction_bids(id) ON DELETE RESTRICT,
    ADD COLUMN winning_amount NUMERIC(14, 2),
    ADD COLUMN closed_at TIMESTAMPTZ;

-- Backfill auctions already closed by the previous scheduler.
-- Withdrawn bids are excluded.
WITH highest_active_bids AS (
    SELECT DISTINCT ON (b.auction_id)
        b.auction_id,
        b.id AS bid_id,
        b.bidder_id,
        b.amount
    FROM auction_bids b
    WHERE b.status = 'ACTIVE'
    ORDER BY b.auction_id, b.amount DESC, b.created_at ASC, b.id ASC
)
UPDATE auctions a
SET
    outcome = CASE
        WHEN h.bid_id IS NOT NULL
             AND (a.reserve_price IS NULL OR h.amount >= a.reserve_price)
            THEN 'BID_WON'
        ELSE 'NO_WINNER'
    END,
    winner_id = CASE
        WHEN h.bid_id IS NOT NULL
             AND (a.reserve_price IS NULL OR h.amount >= a.reserve_price)
            THEN h.bidder_id
        ELSE NULL
    END,
    winning_bid_id = CASE
        WHEN h.bid_id IS NOT NULL
             AND (a.reserve_price IS NULL OR h.amount >= a.reserve_price)
            THEN h.bid_id
        ELSE NULL
    END,
    winning_amount = CASE
        WHEN h.bid_id IS NOT NULL
             AND (a.reserve_price IS NULL OR h.amount >= a.reserve_price)
            THEN h.amount
        ELSE NULL
    END,
    closed_at = a.updated_at
FROM highest_active_bids h
WHERE a.status = 'CLOSED'
  AND a.id = h.auction_id;

-- Closed auctions with no active bids also receive NO_WINNER.
UPDATE auctions
SET
    outcome = 'NO_WINNER',
    closed_at = updated_at
WHERE status = 'CLOSED'
  AND outcome IS NULL;

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_outcome
    CHECK (
        outcome IS NULL
        OR outcome IN ('BID_WON', 'NO_WINNER', 'BUY_NOW')
    );

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_outcome_details
    CHECK (
        (
            status <> 'CLOSED'
            AND outcome IS NULL
            AND winner_id IS NULL
            AND winning_bid_id IS NULL
            AND winning_amount IS NULL
            AND closed_at IS NULL
        )
        OR
        (
            status = 'CLOSED'
            AND outcome = 'NO_WINNER'
            AND winner_id IS NULL
            AND winning_bid_id IS NULL
            AND winning_amount IS NULL
            AND closed_at IS NOT NULL
        )
        OR
        (
            status = 'CLOSED'
            AND outcome = 'BID_WON'
            AND winner_id IS NOT NULL
            AND winning_bid_id IS NOT NULL
            AND winning_amount IS NOT NULL
            AND winning_amount > 0
            AND closed_at IS NOT NULL
        )
        OR
        (
            status = 'CLOSED'
            AND outcome = 'BUY_NOW'
            AND winner_id IS NOT NULL
            AND winning_bid_id IS NULL
            AND winning_amount IS NOT NULL
            AND winning_amount > 0
            AND closed_at IS NOT NULL
        )
    );