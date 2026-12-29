ALTER TABLE auctions
    ADD COLUMN paused_at TIMESTAMPTZ,
    ADD COLUMN paused_from_status VARCHAR(32);

ALTER TABLE auctions
    DROP CONSTRAINT chk_auction_status;

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_status CHECK (status IN (
        'PENDING_REVIEW',
        'APPROVED',
        'REJECTED',
        'SCHEDULED',
        'ACTIVE',
        'PAUSED',
        'CLOSED',
        'CANCELLED'
    ));

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_pause_metadata CHECK (
        (status = 'PAUSED' AND paused_at IS NOT NULL
            AND paused_from_status IN ('APPROVED', 'SCHEDULED', 'ACTIVE'))
        OR
        (status <> 'PAUSED' AND paused_at IS NULL AND paused_from_status IS NULL)
    );

DROP INDEX IF EXISTS uq_auctions_artwork_current_commitment;
CREATE UNIQUE INDEX uq_auctions_artwork_current_commitment
    ON auctions (artwork_id)
    WHERE status IN ('PENDING_REVIEW', 'APPROVED', 'SCHEDULED', 'ACTIVE', 'PAUSED');

ALTER TABLE artworks
    DROP CONSTRAINT IF EXISTS artworks_auction_participation_status_check;

ALTER TABLE artworks
    ADD CONSTRAINT chk_artworks_auction_participation_status CHECK (
        auction_participation_status IN (
            'NOT_SUBMITTED',
            'PENDING_REVIEW',
            'APPROVED',
            'REJECTED',
            'SCHEDULED',
            'ACTIVE',
            'PAUSED',
            'CLOSED',
            'CANCELLED'
        )
    );
