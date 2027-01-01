# Institutional Representative Permissions

Traceability: ART-69 / FR-GOV-005, ART-6 institutional operations, and ART-11 audit.

Institution managers can view all representative records and assign, change, or revoke representative permissions after the institution is verified. Permission scopes are `MANAGER`, `CURATOR_DELEGATE`, and `VIEWER`. Revoked representatives remain visible in the manager list for traceability.

The service checks the institution's current verification status and the actor's active institution-specific manager membership on every representative management request. Representative roles are created when needed, while a manager cannot reactivate a role that an administrator suspended or revoked. The migration backfills the base role for existing active representative memberships without changing any existing administrator-set role state. Institutional actions such as exhibition organization continue to check current global role state, institution verification, membership status, and representative scope. Each institution keeps at least one active manager.

Every representative permission change records `INSTITUTION_REPRESENTATIVE_PERMISSION_CHANGED` in the audit log. Assigning the base `INSTITUTION_REP` authorization also uses the role assignment audit trail.

## API

- `GET /api/v1/institutions/{institutionId}/representatives` lists active and revoked records for an active manager of a verified institution.
- `POST /api/v1/institutions/{institutionId}/representatives` creates or updates one representative record. Use `status: REVOKED` to remove that representative's institution-specific permissions.

## Verification coverage

`InstitutionServiceTest` covers adding multiple representatives, updating scopes, revocation, audit entries, unverified institution denial, and viewer denial. `InstitutionExhibitionAuthorizationServiceTest` covers current role, membership status, scope, and verification checks on institutional exhibition actions. `InstitutionControllerTest` covers the API response and permission-denial mapping.

`InstitutionServiceTest`, `InstitutionExhibitionAuthorizationServiceTest`, and `InstitutionControllerTest` passed in the combined targeted run on 2026-12-31. The full backend run is blocked only by unrelated Testcontainers integration tests that require Docker in this environment.
