-- Preserve the commission context alongside a transaction review for clear presentation.
ALTER TABLE transaction_reviews
    ADD COLUMN commission_id UUID REFERENCES commission_requests(id) ON DELETE RESTRICT;

UPDATE transaction_reviews review
SET commission_id = ct.commission_id
FROM commercial_transactions ct
WHERE ct.id = review.transaction_id
  AND ct.source_type = 'COMMISSION';

CREATE INDEX idx_transaction_reviews_commission
    ON transaction_reviews(commission_id, created_at DESC)
    WHERE commission_id IS NOT NULL;
