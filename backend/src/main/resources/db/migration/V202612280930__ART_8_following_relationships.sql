CREATE TABLE following_relationships (
    id UUID PRIMARY KEY,
    follower_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    account_type VARCHAR(24) NOT NULL,
    account_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_following_account_type
        CHECK (account_type IN ('ARTIST', 'CURATOR', 'INSTITUTION')),
    CONSTRAINT chk_following_not_self
        CHECK (account_type = 'INSTITUTION' OR follower_id <> account_id),
    CONSTRAINT uq_following_relationship
        UNIQUE (follower_id, account_type, account_id)
);

CREATE INDEX idx_following_relationships_feed
    ON following_relationships (follower_id, account_type, created_at DESC);
