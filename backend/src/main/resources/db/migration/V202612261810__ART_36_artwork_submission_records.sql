CREATE TABLE artwork_submissions (
    id UUID PRIMARY KEY,
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE RESTRICT,
    owner_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    type VARCHAR(32) NOT NULL CHECK (type IN ('AUCTION', 'CURATED_EXHIBITION')),
    target_reference VARCHAR(160) NOT NULL,
    submission_details VARCHAR(2500) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reviewer_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    decision_note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at TIMESTAMPTZ
);

CREATE INDEX idx_artwork_submissions_owner_created ON artwork_submissions(owner_id, created_at DESC);
CREATE INDEX idx_artwork_submissions_review ON artwork_submissions(status, created_at);
