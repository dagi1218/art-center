-- ART-3: draft artwork creation fields (FR-AWK-001)
ALTER TABLE artworks ADD COLUMN IF NOT EXISTS creation_date DATE;

CREATE TABLE IF NOT EXISTS artwork_tags (
    artwork_id UUID NOT NULL REFERENCES artworks(id) ON DELETE CASCADE,
    tag        VARCHAR(40) NOT NULL,
    PRIMARY KEY (artwork_id, tag)
);