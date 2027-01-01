
-- Account blocking

CREATE TABLE user_blocks (
    id UUID PRIMARY KEY,

    blocker_id UUID NOT NULL
        REFERENCES users(id) ON DELETE CASCADE,

    blocked_id UUID NOT NULL
        REFERENCES users(id) ON DELETE CASCADE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_user_blocks_no_self_block
        CHECK (blocker_id <> blocked_id),

    CONSTRAINT uq_user_blocks_pair
        UNIQUE (blocker_id, blocked_id)
);

-- Supports efficient lookup of users who have blocked an account.
CREATE INDEX idx_user_blocks_blocked_id
    ON user_blocks (blocked_id);

-- Supports efficient retrieval of accounts blocked by a user.
CREATE INDEX idx_user_blocks_blocker_id
    ON user_blocks (blocker_id);
