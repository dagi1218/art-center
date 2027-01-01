-- ART-88: Internal conversation messages

CREATE TABLE messages (
    id UUID PRIMARY KEY,

    conversation_id UUID NOT NULL
        REFERENCES conversations(id) ON DELETE CASCADE,

    sender_id UUID NOT NULL
        REFERENCES users(id),

    content TEXT NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_messages_conversation_created
    ON messages (conversation_id, created_at, id);

CREATE INDEX idx_messages_sender
    ON messages (sender_id);