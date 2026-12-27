ALTER TABLE artworks
    ADD COLUMN authenticity_declaration VARCHAR(2500),
    ADD COLUMN authenticity_evidence_url VARCHAR(500),
    ADD COLUMN auction_participation_status VARCHAR(32) NOT NULL DEFAULT 'NOT_SUBMITTED'
        CHECK (auction_participation_status IN ('NOT_SUBMITTED', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'SCHEDULED', 'ACTIVE', 'CLOSED', 'CANCELLED'));

UPDATE artworks AS artwork
SET auction_participation_status = CASE auction.status
    WHEN 'PENDING_REVIEW' THEN 'PENDING_REVIEW'
    WHEN 'APPROVED' THEN 'APPROVED'
    WHEN 'REJECTED' THEN 'REJECTED'
    WHEN 'SCHEDULED' THEN 'SCHEDULED'
    WHEN 'ACTIVE' THEN 'ACTIVE'
    WHEN 'LIVE' THEN 'ACTIVE'
    WHEN 'CLOSED' THEN 'CLOSED'
    WHEN 'ENDED' THEN 'CLOSED'
    WHEN 'CANCELLED' THEN 'CANCELLED'
    ELSE 'NOT_SUBMITTED'
END
FROM auctions AS auction
WHERE auction.artwork_id = artwork.id;

CREATE TABLE artwork_status_history (
    id UUID PRIMARY KEY,
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE RESTRICT,
    dimension_name VARCHAR(32) NOT NULL,
    previous_value VARCHAR(2500),
    new_value VARCHAR(2500) NOT NULL,
    actor_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_artwork_status_history_artwork_created ON artwork_status_history(artwork_id, created_at);
