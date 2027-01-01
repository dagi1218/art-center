-- Create auction listings (ART-3)

CREATE TABLE IF NOT EXISTS auctions (
    id              UUID PRIMARY KEY,
    artwork_id      UUID NOT NULL UNIQUE
                    REFERENCES artworks(id) ON DELETE RESTRICT,
    artist_id       UUID NOT NULL
                    REFERENCES users(id) ON DELETE RESTRICT,

    starting_price  NUMERIC(14, 2) NOT NULL,
    reserve_price   NUMERIC(14, 2),
    buy_now_price   NUMERIC(14, 2),
    bid_increment   NUMERIC(14, 2) NOT NULL,

    starts_at       TIMESTAMPTZ NOT NULL,
    ends_at         TIMESTAMPTZ NOT NULL,

    status          VARCHAR(32) NOT NULL DEFAULT 'PENDING_REVIEW',

    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_auction_starting_price
        CHECK (starting_price > 0),

    CONSTRAINT chk_auction_reserve_price
        CHECK (reserve_price IS NULL OR reserve_price >= starting_price),

    CONSTRAINT chk_auction_buy_now_price
        CHECK (buy_now_price IS NULL OR buy_now_price > starting_price),

    CONSTRAINT chk_auction_bid_increment
        CHECK (bid_increment > 0),

    CONSTRAINT chk_auction_schedule
        CHECK (ends_at > starts_at),

    CONSTRAINT chk_auction_status
        CHECK (status IN (
            'PENDING_REVIEW',
            'APPROVED',
            'REJECTED',
            'SCHEDULED',
            'LIVE',
            'ENDED',
            'CANCELLED'
        ))
);

CREATE INDEX IF NOT EXISTS idx_auctions_artist_status
    ON auctions (artist_id, status);

CREATE INDEX IF NOT EXISTS idx_auctions_artwork
    ON auctions (artwork_id);
