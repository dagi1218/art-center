ALTER TABLE commission_requests
    ALTER COLUMN status TYPE VARCHAR(40);

ALTER TABLE commission_requests
    ADD COLUMN previous_status VARCHAR(40),
    ADD COLUMN cancellation_requested_by UUID REFERENCES users(id),
    ADD COLUMN cancellation_reason VARCHAR(1000);

ALTER TABLE commission_requests
    DROP CONSTRAINT chk_commission_status;

ALTER TABLE commission_requests
    ADD CONSTRAINT chk_commission_status CHECK (
        status IN (
            'REQUESTED',
            'PROPOSED',
            'AGREED',
            'IN_PROGRESS',
            'CANCELLATION_REQUESTED',
            'AWAITING_BUYER_CONFIRMATION',
            'COMPLETED',
            'CANCELLED'
        )
    );

CREATE TABLE commission_history (
    id UUID PRIMARY KEY,
    commission_id UUID NOT NULL REFERENCES commission_requests(id),
    actor_id UUID NOT NULL REFERENCES users(id),
    event_type VARCHAR(50) NOT NULL,
    previous_status VARCHAR(40),
    new_status VARCHAR(40),
    note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_commission_history_commission_created
    ON commission_history (commission_id, created_at, id);
