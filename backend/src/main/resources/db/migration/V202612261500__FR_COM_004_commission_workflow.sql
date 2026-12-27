-- FR-COM-004: Persist proposed terms and commission progress.
ALTER TABLE commission_requests
    ADD COLUMN proposed_price_etb NUMERIC(14, 2),
    ADD COLUMN progress_note VARCHAR(1000);

ALTER TABLE commission_requests
    ADD CONSTRAINT chk_commission_proposed_price
    CHECK (proposed_price_etb IS NULL OR proposed_price_etb >= 100.00);
