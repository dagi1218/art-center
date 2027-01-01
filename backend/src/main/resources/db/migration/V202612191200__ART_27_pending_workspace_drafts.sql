-- ART-27: Canonical artworks table supporting private pending-artist drafts (FR-ART-002 / ART-3 baseline)
CREATE TABLE IF NOT EXISTS artworks (
    id                      UUID PRIMARY KEY,
    artist_id               UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    artist_name             VARCHAR(120) NOT NULL,
    title                   VARCHAR(160) NOT NULL,
    medium                  VARCHAR(80) NOT NULL,
    dimensions              VARCHAR(80) NOT NULL,
    year_created            INTEGER NOT NULL,
    price_etb               NUMERIC(14, 2) NOT NULL,
    category                VARCHAR(80),
    description             VARCHAR(2500),
    image_url               VARCHAR(500) NOT NULL,
    commercial_status       VARCHAR(32) NOT NULL DEFAULT 'Available',
    lifecycle_state         VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    visibility              VARCHAR(32) NOT NULL DEFAULT 'PRIVATE',
    authenticity_confirmed  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_artworks_year_created CHECK (year_created BETWEEN 1900 AND 2100),
    CONSTRAINT chk_artworks_price_positive CHECK (price_etb > 0),
    CONSTRAINT chk_artworks_lifecycle_state CHECK (lifecycle_state IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT chk_artworks_visibility CHECK (visibility IN ('PUBLIC', 'UNLISTED', 'PRIVATE')),
    CONSTRAINT chk_artworks_commercial_status CHECK (commercial_status IN ('Available', 'In auction', 'Reserved', 'Sold', 'Exhibited'))
);

CREATE INDEX IF NOT EXISTS idx_artworks_artist_lifecycle_updated
    ON artworks (artist_id, lifecycle_state, updated_at DESC);
