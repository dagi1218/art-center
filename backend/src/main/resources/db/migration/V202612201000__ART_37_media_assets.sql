-- ART-37: media assets attached to artworks (FR-AWK-005).
-- Rows point at the external storage object (object_key) and carry the metadata
-- returned to clients. ON DELETE CASCADE keeps artwork deletion clean.

CREATE TABLE media_assets (
    id          UUID         PRIMARY KEY,
    artwork_id  UUID         NOT NULL REFERENCES artworks (id) ON DELETE CASCADE,
    object_key  VARCHAR(500) NOT NULL,
    url         VARCHAR(500) NOT NULL,
    mime_type   VARCHAR(100) NOT NULL,
    size_bytes  BIGINT       NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_media_assets_artwork_id ON media_assets (artwork_id);