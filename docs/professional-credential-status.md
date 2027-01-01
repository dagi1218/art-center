# Professional Credential Status

Traceability: FR-GOV-001–005 and FR-REV-003; ART-2, ART-7, ART-9, and ART-11.

Identity exposes the internal `ProfessionalCredentialStatusPort` for authorized modules to query a credential by account type and ID. The response keeps three facts separate: the normalized credential state, latest application or institution verification state, and current authorization state. `currentlyValid` is true only for an active, fully verified user account with an approved latest artist or curator application and active role, or for an institution whose current verification status is `VERIFIED`.

Credential states include `NOT_APPLIED`, `UNVERIFIED`, `PENDING`, `APPROVED`, `REJECTED`, `SUSPENDED`, and `REVOKED`. A valid professional badge is derived from this query. Curator profiles and artist profile management use the same current status, and commission eligibility uses the shared state before checking whether the artist accepts commissions. Suspended, revoked, rejected, or unverified credentials therefore cannot display as verified or pass these module checks.

The badge API exposes only currently valid artist and curator credentials. Its scope is explicit: a professional credential badge does not verify artwork authenticity or guarantee transaction reliability. Institutional verification is represented in the institution response and evaluated from the institution's current verification status.

Credential lifecycle changes continue to use their application, authorization, institution verification, and audit services. Those services record decisions and authorization changes in ART-11 audit history. Existing user account suspension remains independent from professional role suspension or revocation.

## Verification coverage

`ProfessionalCredentialStatusServiceTest`, `ProfessionalCredentialBadgeServiceTest`, artist profile, curator profile, and authorization lifecycle coverage passed in the combined targeted run on 2026-12-31. The full backend run is blocked only by unrelated Testcontainers integration tests that require Docker in this environment.
