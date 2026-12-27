ALTER TABLE artworks
    ADD COLUMN visibility_before_archive VARCHAR(32);

ALTER TABLE artworks
    ADD COLUMN administratively_restricted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN administrative_restriction_reason VARCHAR(1000);
