-- A report can produce at most one enforcement decision.
CREATE UNIQUE INDEX uq_moderation_enforcements_report
    ON moderation_enforcements(report_id);

-- Enforcement history is append-only.
CREATE OR REPLACE FUNCTION prevent_moderation_enforcement_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION
        'Moderation enforcement history is immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_moderation_enforcements_immutable
    BEFORE UPDATE OR DELETE ON moderation_enforcements
    FOR EACH ROW
    EXECUTE FUNCTION prevent_moderation_enforcement_mutation();