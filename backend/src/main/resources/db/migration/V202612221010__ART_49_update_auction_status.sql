ALTER TABLE auctions
    DROP CONSTRAINT chk_auction_status;

ALTER TABLE auctions
    ADD CONSTRAINT chk_auction_status
    CHECK (status IN (
        'PENDING_REVIEW',
        'APPROVED',
        'REJECTED',
        'SCHEDULED',
        'ACTIVE',
        'CLOSED',
        'CANCELLED'
    ));
