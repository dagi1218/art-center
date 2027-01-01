
-- ART-87: Direct conversations and participant records

CREATE TABLE conversations (
    id UUID PRIMARY KEY,

    artwork_id UUID,

    direct_key VARCHAR(120) NOT NULL UNIQUE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE conversation_participants (
    id UUID PRIMARY KEY,

    conversation_id UUID NOT NULL
        REFERENCES conversations(id) ON DELETE CASCADE,

    user_id UUID NOT NULL
        REFERENCES users(id) ON DELETE CASCADE,

    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_conversation_participant
        UNIQUE (conversation_id, user_id)
);

CREATE INDEX idx_conversation_participants_user_id
    ON conversation_participants (user_id);

CREATE INDEX idx_conversation_participants_conversation_id
    ON conversation_participants (conversation_id);

CREATE INDEX idx_conversations_created_at
    ON conversations (created_at DESC);
