ALTER TABLE artworks
    ADD COLUMN ownership_details VARCHAR(2500),
    ADD COLUMN provenance_details VARCHAR(2500);

CREATE TABLE sensitive_artwork_changes (
    id UUID PRIMARY KEY,
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE RESTRICT,
    owner_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    change_type VARCHAR(32) NOT NULL CHECK (change_type IN ('PRIMARY_IMAGE', 'OWNERSHIP', 'PROVENANCE', 'AUTHENTICITY')),
    requested_value VARCHAR(2500) NOT NULL,
    evidence_reference VARCHAR(1000) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reviewer_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    decision_note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at TIMESTAMPTZ
);

CREATE INDEX idx_sensitive_artwork_changes_owner_created ON sensitive_artwork_changes(owner_id, created_at DESC);
CREATE INDEX idx_sensitive_artwork_changes_review ON sensitive_artwork_changes(status, created_at);
