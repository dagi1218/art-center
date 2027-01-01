# Artist Authorization Workflow Validation

Traceability: ART-24 (IAM integration validation), ART-25 through ART-32 (ART-2 onboarding and authorization lifecycle), ART-1 (identity), ART-3 (private artwork drafts), and ART-11 (notifications and audit).

This validation suite checks the artist application lifecycle at service and HTTP integration levels.

## Acceptance coverage

| Acceptance criterion | Coverage |
| --- | --- |
| Direct and invitation-based application initiation | `ArtistApplicationServiceTest`, `ArtistInvitationServiceTest` (ART-25, ART-26) |
| Pending workspace, private drafts, and no public artist privileges before approval | `PendingArtistWorkspaceServiceTest`, `IamAuthorizationLifecycleIntegrationTest` (ART-27, ART-3, ART-1) |
| Review approval, rejection, mandatory rejection reason, and reviewer authorization | `ArtistApplicationReviewServiceTest`, `IamAuthorizationLifecycleIntegrationTest` (ART-28) |
| Resubmission, immutable decision history, and draft retention | `ArtistApplicationServiceTest`, `PendingArtistWorkspaceServiceTest`, `IamAuthorizationLifecycleIntegrationTest` (ART-29, ART-30, ART-3) |
| Old incomplete drafts and submitted applications remain available | `PendingArtistWorkspaceServiceTest` (ART-27, ART-25) |
| Suspension, revocation, reinstatement request, approval, and rejection | `ArtistAuthorizationLifecycleServiceTest`, `IamAuthorizationLifecycleIntegrationTest` (ART-31, ART-32) |
| Role action leaves general user account active | `ArtistAuthorizationLifecycleServiceTest` (ART-31) |
| Unauthorized review, invitation, and authorization changes are denied | `ArtistApplicationReviewServiceTest`, `ArtistInvitationServiceTest`, `ArtistAuthorizationLifecycleServiceTest`, `IamAuthorizationLifecycleIntegrationTest` (ART-25, ART-26, ART-28, ART-31, ART-32) |
| IAM, private artwork, notification, and audit integration | `IamAuthorizationLifecycleIntegrationTest`, `PendingArtistWorkspaceServiceTest`, `ArtistInvitationServiceTest`, `PlatformNotificationEventListenerTest` (ART-1, ART-3, ART-11) |

## Results

- Passed in the combined targeted run on 2026-12-31. Artist application, invitation, workspace, authorization lifecycle, profile, IAM integration, and notification tests passed.
- The IAM lifecycle expectation includes the creator's `INSTITUTION_REP` role, assigned when an institution is created.
- NFR profile fixtures now include a valid approved artist application, matching the effective credential checks. A stale Mockito stub in the institution verification denial test was removed. Both suites passed in the combined targeted run.
- The full backend run is blocked by two unrelated Testcontainers tests that require Docker, which is unavailable in this environment.

## Reproduce targeted run

From `backend/`:

```powershell
.\mvnw.cmd test "-Dtest=ArtistApplicationServiceTest,ArtistApplicationReviewServiceTest,ArtistInvitationServiceTest,PendingArtistWorkspaceServiceTest,ArtistAuthorizationLifecycleServiceTest,IamAuthorizationLifecycleIntegrationTest,PlatformNotificationEventListenerTest"
```
