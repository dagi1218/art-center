-- ART-10: Archive conversations independently for each participant

ALTER TABLE conversation_participants
ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_conversation_participants_user_archived
ON conversation_participants (user_id, archived);
