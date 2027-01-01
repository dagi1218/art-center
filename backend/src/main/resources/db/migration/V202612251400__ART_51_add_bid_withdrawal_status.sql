ALTER TABLE auction_bids
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE';

ALTER TABLE auction_bids
    ADD CONSTRAINT chk_auction_bid_status
    CHECK (status IN ('ACTIVE', 'WITHDRAWN'));

CREATE INDEX idx_auction_bids_active_highest
    ON auction_bids (
        auction_id,
        amount DESC,
        created_at ASC
    )
    WHERE status = 'ACTIVE';