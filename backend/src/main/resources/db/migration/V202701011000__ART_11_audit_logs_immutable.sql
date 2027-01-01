CREATE OR REPLACE FUNCTION prevent_audit_log_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Audit log entries are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION prevent_audit_log_mutation();

ALTER TABLE notification_dispatch_audits
    DROP CONSTRAINT IF EXISTS notification_dispatch_audits_notification_id_fkey,
    DROP CONSTRAINT IF EXISTS notification_dispatch_audits_recipient_id_fkey;

CREATE OR REPLACE FUNCTION prevent_notification_dispatch_audit_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Notification dispatch audit entries are immutable';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_notification_dispatch_audits_immutable
    BEFORE UPDATE OR DELETE ON notification_dispatch_audits
    FOR EACH ROW
    EXECUTE FUNCTION prevent_notification_dispatch_audit_mutation();
