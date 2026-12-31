# Curator and Institutional Governance Validation

Traceability: FR-GOV-001–005; ART-7; integrations with ART-1 IAM, ART-6 institutional operations, ART-11 audit, and ART-9 credential display.

| Acceptance area | Coverage |
| --- | --- |
| Direct curator application and invitation acceptance/application linkage | `CuratorOnboardingServiceTest` checks direct pending submission, matching invitation acceptance, email mismatch denial, and submitting an application with its accepted invitation. |
| Curator privileges only after approval | `CuratorApplicationReviewServiceTest` checks that approval grants the active CURATOR role and creates a profile; rejection grants no role; public profile access requires a current badge. |
| Institution creation defaults to Unverified | `InstitutionServiceTest` and `InstitutionControllerTest` check the default and disabled verified privileges. |
| Institution verification approval and rejection | `InstitutionVerificationServiceTest` checks pending submission, verified approval, unverified rejection, notification events, audit history, and non-admin denial. |
| Multiple representatives and permission changes | `InstitutionServiceTest` adds multiple representatives, edits scopes, revokes permissions, checks audit history, and enforces the active manager invariant. |
| ART-6 enforcement | `InstitutionExhibitionAuthorizationServiceTest` checks current global role, active membership, institution verification, and scope on institutional exhibition actions. |
| Credential synchronization | `ProfessionalCredentialStatusServiceTest`, `ProfessionalCredentialBadgeServiceTest`, and curator profile tests cover current approved, pending, rejected, suspended, revoked, and unverified states. |
| Unauthorized access | Curator onboarding/review, institution verification, service, and controller tests cover non-admin invitations/reviews, unverified institution management, viewer denial, stale global roles, and API 403 responses. |

## Test execution

The combined targeted run passed on 2026-12-31: 112 tests across curator onboarding and review, institution verification and representatives, ART-6 enforcement, credential synchronization, IAM, artist authorization, notification/audit integration, and NFR access/privacy checks. The full backend run is blocked by two unrelated Testcontainers tests that require Docker in this environment. The initial run exposed stale test expectations and fixtures: institution creation assigns the creator `INSTITUTION_REP`, NFR artist profile checks require an approved application, and one denial test had an unnecessary mock stub. These were corrected, then the targeted suites passed.

Reproduce the governance-specific suites from `backend/`:

```powershell
.\mvnw.cmd test "-Dtest=CuratorOnboardingServiceTest,CuratorApplicationReviewServiceTest,InstitutionServiceTest,InstitutionVerificationServiceTest,InstitutionExhibitionAuthorizationServiceTest,InstitutionControllerTest,ProfessionalCredentialStatusServiceTest,ProfessionalCredentialBadgeServiceTest"
```

Any failures should be recorded against the related ART-7 or ART-6 ticket with the failing test name, expected behavior, and observed result. Audit-specific assertions are included in the curator application, institution verification, representative permission, and role assignment coverage.
