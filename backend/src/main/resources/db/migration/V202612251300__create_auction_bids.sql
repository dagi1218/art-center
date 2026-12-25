
CREATE TABLE auction_bids (
    id          UUID PRIMARY KEY,
    auction_id  UUID NOT NULL
                REFERENCES auctions(id) ON DELETE RESTRICT,
    bidder_id   UUID NOT NULL
                REFERENCES users(id) ON DELETE RESTRICT,

    amount      NUMERIC(14, 2) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_auction_bid_amount
        CHECK (amount > 0)
);

CREATE INDEX idx_auction_bids_auction_amount
    ON auction_bids (auction_id, amount DESC);

CREATE INDEX idx_auction_bids_auction_history
    ON auction_bids (auction_id, created_at DESC);
