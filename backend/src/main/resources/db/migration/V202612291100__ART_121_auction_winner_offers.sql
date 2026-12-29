CREATE TABLE auction_sale_offers (
    id                          UUID PRIMARY KEY,
    auction_id                  UUID NOT NULL REFERENCES auctions(id) ON DELETE RESTRICT,
    bid_id                      UUID NOT NULL REFERENCES auction_bids(id) ON DELETE RESTRICT,
    bidder_id                   UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    bid_amount                  NUMERIC(14, 2) NOT NULL,
    status                      VARCHAR(32) NOT NULL,
    payment_report_status       VARCHAR(32) NOT NULL DEFAULT 'NOT_REPORTED',
    response_deadline_at        TIMESTAMPTZ NOT NULL,
    payment_report_deadline_at  TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at                TIMESTAMPTZ,
    payment_reported_at         TIMESTAMPTZ,
    failure_reason              VARCHAR(500),

    CONSTRAINT uq_auction_sale_offer_bid UNIQUE (auction_id, bid_id),
    CONSTRAINT chk_auction_sale_offer_status CHECK (status IN (
        'PENDING_RESPONSE', 'AWAITING_PAYMENT_REPORT', 'PAYMENT_REPORTED',
        'RESPONSE_DEADLINE_MISSED', 'PAYMENT_DEADLINE_MISSED',
        'DECLINED', 'FAILED', 'CANCELLED'
    )),
    CONSTRAINT chk_auction_payment_report_status CHECK (payment_report_status IN (
        'NOT_REPORTED', 'REPORTED_PAID', 'REPORTED_NOT_PAID', 'DEADLINE_MISSED'
    )),
    CONSTRAINT chk_auction_sale_offer_bid_amount CHECK (bid_amount > 0),
    CONSTRAINT chk_auction_payment_deadline_after_accept CHECK (
        payment_report_deadline_at IS NULL OR responded_at IS NOT NULL
    ),
    CONSTRAINT chk_auction_failure_reason CHECK (
        status NOT IN ('FAILED', 'CANCELLED') OR failure_reason IS NOT NULL
    )
);

CREATE INDEX idx_auction_sale_offers_response_deadline
    ON auction_sale_offers (status, response_deadline_at);

CREATE INDEX idx_auction_sale_offers_payment_deadline
    ON auction_sale_offers (status, payment_report_deadline_at)
    WHERE payment_report_deadline_at IS NOT NULL;

CREATE INDEX idx_auction_sale_offers_auction_history
    ON auction_sale_offers (auction_id, created_at, id);
