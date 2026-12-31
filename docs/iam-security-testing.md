# IAM Security and Integration Testing (`ART-24`)

Artist application, authorization, private-draft, notification, and audit coverage is tracked in [Artist Authorization Workflow Validation](artist-authorization-validation.md), including the ART-2 lifecycle linked to this ART-24 IAM test work.

Professional credential state and badge validation is tracked in [Professional Credential Status](professional-credential-status.md), including current authorization and ART-11 audit expectations.

Curator applications, institutional verification, representative permissions, ART-6 enforcement, and governance denial cases are mapped in [Curator and Institutional Governance Validation](curator-institutional-governance-validation.md).

This note records the Identity and Access Management verification for FR-IAM-001–006, mandatory phone verification, and UC-01. The tests exercise HTTP endpoints against a real persistence layer. They do not mock the identity services.

## How to run

From `backend/`:

```powershell
.\mvnw.cmd test "-Dtest=IamRegistrationIntegrationTest,IamContactVerificationIntegrationTest,IamAuthenticationSecurityIntegrationTest,IamAuthorizationLifecycleIntegrationTest"
```

The full backend suite is:

```powershell
.\mvnw.cmd test
```

## Acceptance coverage

| Criterion | Coverage | Result |
| --- | --- | --- |
| Registration, duplicate email, duplicate verified phone | `IamRegistrationIntegrationTest` | Pass |
| Email and SMS success, expiry, invalid attempts, resend limits, delivery failures | `IamContactVerificationIntegrationTest` | Pass |
| Activation only after both email and phone are verified | `IamContactVerificationIntegrationTest`, `IamRegistrationIntegrationTest` | Pass |
| Authentication, logout, session expiry, password recovery | `IamAuthenticationSecurityIntegrationTest`, existing session and recovery integration tests | Pass |
| Multiple roles, authorization boundaries, role changes | `IamAuthorizationLifecycleIntegrationTest`, `RoleAuthorizationIntegrationTest` | Pass |
| Deactivated, suspended, deleted/anonymized accounts | `IamAuthenticationSecurityIntegrationTest`, `AccountLifecycleIntegrationTest`, `PrivacyIntegrationTest` | Pass |
| Unauthorized access, brute-force/rate limits, sensitive-data leakage | Registration, authentication, and authorization integration tests | Pass |
| ART-2 and ART-7 identity contracts | Artist apply/approve, curator apply/approve, unverified institution create | Pass |

## Latest results

- ART-24 integration classes: 32 tests, 0 failures
- Full backend suite: 723 tests, 0 failures, 1 skipped
- Live check on a fresh Postgres database: register, duplicate email/phone, pending login rejection, email and SMS verification, login, anonymous `401`, wrong-password `401`, buyer admin `403`, foreign-origin mutation `403`, logout revocation

## Unresolved security notes

These items are current platform behavior, not failing tests:

- Repeated failed logins are blocked after `LOGIN_MAX_FAILURES` (default 5). The blocked response stays `401 INVALID_CREDENTIALS` so callers cannot tell a lockout from a wrong password.
- Login, registration, email, SMS, and password-reset limiters are in-memory. A process restart clears the counters.
- Cookie-authenticated mutations with a foreign `Origin` are rejected with `403`. Spring CORS currently returns that rejection before the same-origin CSRF filter writes `CSRF_ORIGIN_REJECTED`.
- A missing `Origin` header is still allowed, matching the current CSRF filter rule for non-browser clients.
- Google sign-in still requires real `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` for a full provider round-trip. Placeholder values remain unconfigured and cannot establish a session.
# Professional credential status validation is documented in [professional-credential-status.md](professional-credential-status.md).
