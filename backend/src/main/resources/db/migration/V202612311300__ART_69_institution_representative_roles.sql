-- Ensure existing active institution memberships have the base role required by current authorization checks.
-- Preserve any existing suspended or revoked role state so administrator decisions remain authoritative.
INSERT INTO user_roles (id, user_id, role_type, authorization_state, granted_at)
SELECT gen_random_uuid(), representative.user_id, 'INSTITUTION_REP', 'ACTIVE', NOW()
FROM institution_representatives representative
WHERE representative.status = 'ACTIVE'
ON CONFLICT (user_id, role_type) DO NOTHING;
