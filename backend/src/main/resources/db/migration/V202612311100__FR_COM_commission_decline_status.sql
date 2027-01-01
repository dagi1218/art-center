ALTER TABLE commission_requests
    DROP CONSTRAINT chk_commission_status;

ALTER TABLE commission_requests
    ADD CONSTRAINT chk_commission_status CHECK (
        status IN (
            'REQUESTED',
            'PROPOSED',
            'DECLINED',
            'AGREED',
            'IN_PROGRESS',
            'CANCELLATION_REQUESTED',
            'AWAITING_BUYER_CONFIRMATION',
            'COMPLETED',
            'CANCELLED'
        )
    );
