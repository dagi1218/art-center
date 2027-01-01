CREATE TABLE recommendation_preferences (
    user_id UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    preferred_categories TEXT NOT NULL DEFAULT '[]',
    preferred_mediums TEXT NOT NULL DEFAULT '[]'
);
