# Security, Privacy and Maintainability Verification (`ART-115`)

This note records the ART-115 verification of NFR-S01–S10, NFR-PR01–PR06, NFR-M01–M07 and NFR-EX01–EX04. The checks complement feature acceptance tests, [IAM security testing](iam-security-testing.md), and the ART-99 audit trail. They exercise HTTP APIs, persistence, configuration and documented recovery procedures across the existing modules.

## How to run

From `backend/`:

```powershell
.\mvnw.cmd test "-Dtest=NfrPasswordSessionIntegrationTest,NfrAccessControlIntegrationTest,NfrPrivacyAuditIntegrationTest,NfrUploadOwaspIntegrationTest,NfrMaintainabilityTest,NfrAuditImmutabilityPostgresTest"
```

The full backend suite is:

```powershell
.\mvnw.cmd test
```

`NfrAuditImmutabilityPostgresTest` needs Docker because the audit immutability trigger is PostgreSQL `plpgsql`. The H2 test profile does not apply Flyway, so that trigger cannot be proven on H2.

## Acceptance coverage

| Criterion | Evidence | Result |
| --- | --- | --- |
| Passwords use an approved adaptive hash with secure parameters | `NfrPasswordSessionIntegrationTest`, `NfrMaintainabilityTest`; live `users.password_hash` starts with `$2a$12$` | Pass |
| Authenticated traffic uses HTTPS with TLS 1.2+ in deployed environments | Production cookies default to `Secure`; Compose and Spring Boot listen on HTTP and expect TLS termination at the deployment edge | Documented |
| Every protected API operation performs server-side authorization | `SecurityConfig` (`/api/v1/admin/**` requires `ADMIN`; remaining unmatched routes require authentication), method security, and NFR access-control tests | Pass |
| Unauthorized users cannot access private messages, drafts or restricted content | `NfrAccessControlIntegrationTest`; live conversation, draft and upload checks | Pass |
| Secure session/token generation, storage and invalidation | HttpOnly `SameSite=Lax` cookies, HS256 tokens, refresh rotation, logout revocation, tampered and unbound tokens rejected | Pass |
| Sensitive admin operations require authorization and create protected audit records | Buyer/anonymous callers receive `403`/`401` on audit and observability endpoints; `PUT`/`DELETE` of audit logs is rejected; PostgreSQL trigger blocks ordinary `UPDATE`/`DELETE` | Pass |
| OWASP Top 10 coverage and uploaded-file type, size and content validation | Foreign `Origin` mutations `403`; injection-like login and search do not leak SQL or drop `users`; artwork media rejects unauthenticated, executable, fake-image and oversized uploads | Pass |
| Contact information, credentials and private messages are private by default | Public and private artist profiles omit email, phone and password fields; privacy export/delete require the owner session and password | Pass |
| Eligible personal data is deleted or anonymized; retained records stay protected | Deletion with retained commissions returns `409 ACCOUNT_HAS_RETAINED_RECORDS`; anonymization removes identifiers, keeps the commission and audit rows, and blocks later sign-in | Pass |
| Visual-discovery reference images follow access, retention and deletion policy | Discovery reads the upload into memory, validates type/size/content, and does not write the file to disk; internal calls require `X-Internal-Token` | Pass |
| Modular boundaries, automated tests, structured logs, monitoring, versioned docs, rollback/recovery | Correlation IDs, health/liveness/readiness, admin notification-failure and email-delivery observability, OpenAPI `1.0.0`, backup/restore scripts and docs | Pass |
| Commercial eligibility, authorization and auction rules independently testable | Existing unit tests for bid eligibility, authorization, commercial transactions, auction offers and artwork visibility | Pass |
| Architecture can add roles, notification categories/channels and replace discovery without changing core ownership rules | One account holds multiple roles; notification categories and email/SMS/media/discovery ports exist | Pass |

## Latest results

- ART-115 NFR classes: 22 tests, 0 failures
- Full backend suite: 745 tests, 0 failures, 1 skipped
- Live check on a fresh Postgres database: BCrypt cost 12, HttpOnly `SameSite=Lax` cookies, anonymous and stranger denial for conversations and drafts, buyer denial for audit/observability, injection-like login and search, foreign-origin logout `403` with the session still valid, executable upload rejected, PNG upload accepted, audit `UPDATE`/`DELETE` rejected by the PostgreSQL trigger, discovery reference-image token/type/content checks, logout revocation

## Retention procedure

`POST /api/v1/privacy/delete` is the approved retention procedure.

- `DELETION` removes eligible personal data only when no retained records remain.
- If retained records exist, the response is `409 ACCOUNT_HAS_RETAINED_RECORDS` and the owner may choose `ANONYMIZATION`.
- Anonymization replaces identifiers, sets the account to `ANONYMIZED`, and blocks later sign-in.
- Retained categories currently include account lifecycle history, applications and invitations, institutions, artworks and submissions, auctions and bids, commissions, reservations, purchase agreements, commercial transactions, transaction reviews, reports, conversations and messages, and administrator suspension records.
- Audit rows remain after anonymization and cannot be updated or deleted through ordinary application operations.

## Reference-image policy

Visual discovery accepts a caller-supplied reference image only for ranking.

- The backend public endpoint is `POST /api/v1/discovery/recommendations/similar-by-image`.
- The Python service accepts the same ranking request only with a valid `X-Internal-Token`.
- Allowed types are matching JPEG, PNG and WebP files. Empty, corrupt, mismatched and oversized files are rejected.
- The service reads the bytes into memory (`await file.read`, `Image.open(BytesIO(...))`) and does not persist the reference image.
- Because the file is not stored, there is no later download, retention TTL or delete API for reference images. Artwork media follows the separate artwork storage and visibility rules.

## HTTPS and TLS

Local Compose and the Spring Boot process listen on HTTP. `application-prod.yml` and `docker-compose.prod.yml` set `AUTH_COOKIE_SECURE` to true by default so session cookies are marked `Secure` in deployed environments. TLS 1.2 or higher is a deployment-edge requirement: the reverse proxy or host terminator must present HTTPS to browsers and forward to the application. The application itself does not configure `server.ssl`.

## Unresolved notes

These items describe current platform behavior that the ART-115 tests record as remaining notes:

- HTTPS/TLS 1.2+ is not terminated by the application containers. Deployed environments must provide it at the edge before authenticated cookies are sent.
- Local and test profiles leave `cookie-secure` false so HTTP development still works. Production defaults it to true.
- Spring Security default headers include `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`. A Content-Security-Policy header is not configured.
- A missing `Origin` header is still allowed, matching the current CSRF filter rule for non-browser clients. Foreign origins are rejected with `403`.
- Login, registration, email, SMS and password-reset limiters are in-memory. A process restart clears the counters.
- The H2 test profile does not create the Flyway `exhibitions` table, so default discovery search (`type=ALL`) is a PostgreSQL/live check. Artwork search remains parameterized and left the `users` table intact.
- Identity code does not import other modules' infrastructure. Several other modules still import another module's repository directly, and the repository has no ArchUnit rule for that boundary.
- Backup RPO of 24 hours and RTO of 4 hours remain proposed targets. [Database backup and recovery](operations/database-backup-recovery.md) records that they have not been operationally measured.
- `docs/decisions.md` still lists explicit retention-notice wording as an ART-118 consistency item. The API already returns the retained-record categories when deletion is blocked.
