# ArtCenter REST API & Schema Conventions (`ART-119`)

Follow these rules across all 9 backend modules (`backend/`) and frontend API consumers (`frontend/`) so all six teammates can integrate in parallel without interface drift.

---

## 1. Base URLs & Proxy Behavior

| Caller | Base URL | Notes |
| --- | --- | --- |
| **Next.js Client / Server** | `/api/v1/...` | Runtime Route Handler at `frontend/src/app/api/[...path]/route.ts` forwards to `BACKEND_INTERNAL_URL` |
| **Spring Boot Direct (Swagger / Postman)** | `http://localhost:8080/api/v1/...` | Live OpenAPI JSON at `/v3/api-docs`, Swagger UI at `/swagger-ui.html` |
| **Python Discovery (Internal only)** | `http://localhost:8001/v1/...` | Called only by `backend/` with `X-Internal-Token` (`docs/api/discovery-internal.yaml`); never exposed to browsers |

---

## 2. Standard Request / Response Formats

- **JSON Property Casing:** `camelCase` (`firstName`, `priceEtb`, `artistId`).
- **Identifiers:** UUID v4 strings (`36` chars).
- **Timestamps:** ISO-8601 UTC strings (`2026-12-18T12:15:00Z`), stored in PostgreSQL `TIMESTAMPTZ`.
- **Currency:** Ethiopian Birr (`ETB`), suffixed with `Etb` (`priceEtb`, `startingPriceEtb`, `amountEtb`, `budgetEtb`) as JSON numbers (`BigDecimal` in Java).
- **Pagination Envelope (`PageResponse`):** Accepts `page` (`0`-based, default `0`) and `size` (default `20`, max `100`):
  ```json
  {
    "items": [],
    "page": 0,
    "size": 20,
    "totalElements": 0,
    "totalPages": 0
  }
  ```
- **Standard Error Envelope (`ApiError`):** Produced automatically by `GlobalExceptionHandler.java` for `400`, `401`, `403`, `404`, `409`, `429`:
  ```json
  {
    "timestamp": "2026-12-18T12:15:00Z",
    "status": 409,
    "error": "Conflict",
    "code": "ARTWORK_ALREADY_RESERVED",
    "message": "Artwork is currently reserved by another buyer.",
    "path": "/api/v1/artworks/...",
    "fieldErrors": {}
  }
  ```

---

## 3. Authentication, Roles & Commercial Idempotency

- **Cookies:** `POST /api/v1/auth/login` sets `HttpOnly`, `SameSite=Lax` cookies (`artcenter_access`, `artcenter_refresh`). Google OAuth2 enters at `/oauth2/authorization/google`. Always call `apiFetch(...)` with `credentials: "include"`—never store JWTs in `localStorage`.
- **Google sign-in (`ART-23`):** The backend validates the Google ID token before linking or creating an account. An existing email is linked to the same user; a new Google email creates one pending buyer account. Google can satisfy email verification, but phone verification remains mandatory. A session cookie is issued only for an `ACTIVE` account with verified email and phone. Incomplete accounts receive a short-lived ticket for `POST /api/v1/auth/oauth/phone`, then complete `POST /api/v1/auth/sms/verify` and sign in again. Provider failure, an unverified Google email, or missing `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` cannot establish a session.
- **IAM security testing (`ART-24`):** Registration, contact verification, login, session, recovery, role, lifecycle, and ART-2/ART-7 identity contracts are covered by HTTP integration tests. Results and remaining security notes are in [IAM security testing](../iam-security-testing.md).
- **NFR verification (`ART-115`):** Password hashing, session cookies, access control, privacy retention, audit immutability, upload validation, correlation IDs and extensibility checks are recorded in [NFR verification](../nfr-verification.md).
- **Session expiry and renewal (ART-18):** Access cookies last `JWT_ACCESS_EXPIRATION_MINUTES` (default 15). Refresh cookies last `JWT_REFRESH_EXPIRATION_DAYS` (default 7). `POST /api/v1/auth/refresh` uses the refresh cookie to issue a new access cookie and rotate the refresh cookie. `POST /api/v1/auth/logout` revokes the current refresh-token session and clears both cookies. A revoked or expired session cannot call protected operations. Session credentials stay in HttpOnly cookies and are not returned in JSON bodies, URLs, or logs.
- **Role & Verification Enforcement:**
  - Protected routes check active roles (`BUYER`, `ARTIST`, `CURATOR`, `INSTITUTION_REP`, `ADMIN`) via Spring Security `@PreAuthorize` or `CurrentUserPort` / `AuthorizationService`.
  - A role name is not proof of approval. Only `user_roles.authorization_state = ACTIVE` grants that role on the next request. Pending, rejected, suspended, or revoked assignments stay on the same account and do not remove unrelated ACTIVE roles.
  - `GET /api/v1/auth/me` requires `CookieAuth` and returns the current `UserProfile`, including only currently ACTIVE roles.
  - `POST /api/v1/auth/password/forgot` always returns `202` for a valid email so callers cannot tell whether the address is registered. Reset tokens are random, hashed, single-use, and expire after `PASSWORD_RESET_TOKEN_EXPIRATION_MINUTES` (default 30). Requests are limited to `PASSWORD_RESET_MAX_PER_HOUR` (default 5). `POST /api/v1/auth/password/reset` replaces the password and revokes existing refresh sessions. The token stays in the email link and is not written to logs.
  - `PATCH /api/v1/users/me` updates only the caller's first name, last name, and bio. It cannot change email, phone, verification flags, roles, or account status.
  - **Account lifecycle (`ART-21`):** `POST /api/v1/users/me/deactivate` sets `DEACTIVATED`, revokes sessions, and returns `409` when auctions, bids, commissions, reservations, or pending confirmations remain. Records are retained. The owner restores a deactivated account with `POST /api/v1/auth/reactivate`. An administrator suspends or reinstates an account through `POST /api/v1/admin/accounts/{userId}/suspend` and `.../reinstate`, recording actor, reason, and timestamp. `SUSPENDED` and `DEACTIVATED` stay distinct: login returns `ACCOUNT_SUSPENDED` or `ACCOUNT_DEACTIVATED`. Role suspension remains ART-31.
  - **Personal data and deletion (`ART-22`, `ART-97`):** `GET /api/v1/privacy/me` returns the owner's personal data. `POST /api/v1/privacy/export` re-checks the password and returns a completed export. `POST /api/v1/privacy/delete` requires `operation` `DELETION` or `ANONYMIZATION` plus the current password. Deletion is allowed only when no retained records remain; otherwise the response is `409 ACCOUNT_HAS_RETAINED_RECORDS` and the owner may anonymize. Anonymization replaces identifiers, keeps retained records, sets `ANONYMIZED`, and blocks later sign-in. Outstanding obligations return `409 ACCOUNT_HAS_OUTSTANDING_OBLIGATIONS`. Request status is available from `GET /api/v1/privacy/requests` and `GET /api/v1/privacy/requests/{requestId}`.
  - **Content visibility (`ART-98`):** Search and discovery return only published `PUBLIC` artworks that are not moderation-restricted or administratively restricted. `GET /api/v1/artworks/{artworkId}` and artwork media allow direct access to published `PUBLIC` and `UNLISTED` items. Draft, private, archived, and restricted artworks stay hidden from other callers. Administrative and moderation restrictions override ordinary visibility. Auction listing, auction detail, bid history, and bid placement follow the same artwork visibility rules.
  - **Audit trail (`ART-99`):** Sensitive administrative, authorization, institutional, moderation, auction, and security operations write an append-only `audit_logs` record with actor, action, target, previous state, new state, reason, and timestamp. `GET /api/v1/admin/audit-logs` is administrator-only and supports `page`, `size`, and optional `targetType`. Records cannot be updated or deleted, remain after account or inbox deletion, and omit passwords, tokens, OTP codes, and other secrets.
  - Commercial/onboarding mutations (`x-requires-verified-contact: true` in `openapi.yaml`) also require `emailVerified == true && phoneVerified == true`.
- **Idempotency (`idempotency_keys`):** Auction bid and Buy-Now mutations require `Idempotency-Key: <uuid>`. Direct-sale reservation and purchase-agreement mutations run inside `@Transactional` blocks while locking the artwork row with PostgreSQL `PESSIMISTIC_WRITE`; the database also enforces one active reservation per artwork.

---

## 4. Module Endpoint Inventory & Owners

Full schemas, validation constraints, error responses, and examples are in [openapi.yaml](openapi.yaml) (`141` paths, `164` HTTP operations, `101` schemas).

| Module (`com.artcenter.*`) | Owner | Primary Endpoints |
| --- | --- | --- |
| `common` / `Operations` | **Biruktawit** | `GET /health` |
| `identity` (`Auth`, `Users`, `Privacy`) | **Obssa** | `/auth/{register,verify-email,sms/send,sms/verify,oauth/phone,login,refresh,logout,password/forgot,password/reset,me}`, `PATCH /users/me`, `POST /users/me/deactivate`, `POST /auth/reactivate`, `GET /privacy/{me,requests,requests/{requestId}}`, `POST /privacy/{export,delete}` |
| `identity` (`Onboarding`) & `admin` (`Governance`) | **Dagimawi** | `/onboarding/artist/{apply,application,invitations,invitations/{token}/accept,workspace,workspace/drafts,reinstatement}`, `/onboarding/curator/apply`, `/institutions*`, `/artists/{id}`, `/artists/me/profile` |
| `artwork` | **Natanim** | `/artworks*`, `/artworks/{id}/{publish,archive,restore,media}` |
| `sales` | **Abel** | `POST /inquiries`, `/commissions*`, `/artworks/{id}/reservations`, `/purchase-agreements`, `/reservations/{id}/release` |
| `auction` | **Biruktawit** | `/auctions*`, `/auctions/{id}/{bids,bids/{bidId},buy-now,cancel}` |
| `exhibition` | **Natanim** | `/exhibitions*`, `/exhibitions/{id}/{submissions,submissions/{submissionId}/decision,room}` |
| `discovery` | **Aaron** | `/discovery/{search,recommendations,similarity-search,trending,preferences}`, `GET /feed`, `GET /following`, `/accounts/{type}/{id}/follow`, `/artists/{id}/follow` (legacy) |
| `trust` | **Abel & Biruktawit** | `POST /reviews`, `GET /artists/{id}/reviews`, `POST /reports`, `POST /moderation/appeals` |
| `communication` | **Abel & Aaron** | `/conversations*`, `/users/{id}/block`, `/notifications*` |
| `admin` | **Dagimawi, Biruktawit, Obssa** | `/admin/{applications*,roles/{userId}/revoke,reports*,auctions/{id}/intervene,audit-logs}`, `/admin/accounts/{userId}/{suspend,reinstate}` |

---

## 5. 5-Minute Walkthrough: How to Read & Use This Contract

1. **Find your feature endpoints:** Open [openapi.yaml](openapi.yaml) in VS Code (OpenAPI Preview extension) or paste it into `editor.swagger.io` and jump to your module `tag`. Once backend boots locally, live Springdoc Swagger UI is also at `http://localhost:8080/swagger-ui.html`.
2. **Check auth & role rules:** Look for `security: CookieAuth` and `x-required-roles` / description notes before writing controller `@PreAuthorize` guards or React route guards.
3. **Test against Swagger / Postman first:** Import [artcenter.postman.json](artcenter.postman.json) into Postman (`baseUrl = http://localhost:8080` or `http://localhost:3000`).
4. **Consume cleanly in Next.js:** Add matching TypeScript interfaces to [api.ts](../../frontend/src/types/api.ts) and send requests with `apiFetch(...)` from [client.ts](../../frontend/src/lib/api/client.ts) using relative paths like `/api/v1/artworks` (never hardcode `http://localhost:8080` in client components!).

---

## 6. Flagged `ART-118` Unresolved Policy Questions

Until the team signs off in `docs/decisions.md` (`ART-118`), keep behavior behind clear configuration/comments rather than hard-coded assumptions on these endpoints:

- `POST /inquiries`: Confirm whether buyer inquiries remain permitted on `Reserved` artworks (with warning UI) or return `409 Conflict`.
- `PATCH /commissions/{id}` & `POST /admin/roles/{userId}/revoke`: Confirm behavior for in-progress commissions if either participant's role/account is suspended.
- `POST /admin/auctions/{auctionId}/intervene`: Finalize minimum outage extension thresholds (`FR-OPS-005`).
- `GET /exhibitions/{exhibitionId}`: Confirm fallback curator reassignment rules if an exhibition's curator is suspended.
- `POST /reviews` & `POST /privacy/delete`: Confirm `"Deleted User"` display rules and explicit retention notice text (`FR-OPS-001`).

---

## 7. Flyway & Contract Change Process

- **Flyway Migration Rule (Conflict-Free for 6 Devs):** Never use `V2__`, `V3__`. Always use `V<YYYYMMDDHHmm>__ART_<ticket>_<desc>.sql` (`out-of-order: true` is enabled).
- **Proposing a Contract Change:**
  1. Update [openapi.yaml](openapi.yaml) in your PR before or alongside your backend/frontend code.
  2. Include changed paths/fields in the PR summary and request review from the paired frontend/backend owner of that module before merging to `dev`.
