-- Approved artist public professional profiles and optional commission rates (ART-116).
-- Private contact information (email, phone_number) intentionally excluded from this table.

CREATE TABLE IF NOT EXISTS artist_profiles (
    user_id                  UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    display_name             VARCHAR(120) NOT NULL,
    headline                 VARCHAR(160),
    bio                      TEXT,
    location                 VARCHAR(120),
    primary_medium           VARCHAR(80),
    website_url              VARCHAR(500),
    social_links             TEXT NOT NULL DEFAULT '[]',
    portfolio_urls           TEXT NOT NULL DEFAULT '[]',
    open_for_commissions     BOOLEAN NOT NULL DEFAULT FALSE,
    starting_commission_etb  NUMERIC(14, 2),
    commission_rates_note    TEXT,
    commission_rates_json    TEXT NOT NULL DEFAULT '[]',
    visibility               VARCHAR(32) NOT NULL DEFAULT 'PUBLIC',
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_artist_profile_visibility
        CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    CONSTRAINT chk_artist_starting_commission_non_negative
        CHECK (starting_commission_etb IS NULL OR starting_commission_etb >= 0)
);

CREATE INDEX IF NOT EXISTS idx_artist_profiles_visibility_updated
    ON artist_profiles (visibility, updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_artist_profiles_medium
    ON artist_profiles (primary_medium);
