# ArtCenter Architecture

## 1. System Topology

```text
Browser ──HTTPS──▶ Next.js 16 (App Router, :3000)
                      │  (/api/* runtime Route Handler -> BACKEND_INTERNAL_URL)
                      ▼
               Spring Boot 3.5 Modular Monolith (:8080)
                 ├── JDBC ──────────────▶ PostgreSQL 17 (:5432)
                 ├── Internal REST ─────▶ Python FastAPI Discovery (:8001)
                 ├── HTTPS API ─────────▶ Cloudinary (Media Storage / Local dev)
                 ├── SMTP / TLS ────────▶ Mailpit (dev) / Brevo (demo)
                 └── HTTPS API ─────────▶ AfroMessage / Console (SMS OTP)
```

## 2. Backend Modular Monolith Subsystems & Team Ownership (`com.artcenter.*`)

Each package inside `backend/src/main/java/com/artcenter/` follows a strict 4-layer boundary (`api/`, `application/`, `domain/`, `infrastructure/`). Cross-module calls must go through `application/` facades or Spring `ApplicationEvent`s—never another module's `infrastructure/` repository.

**Balanced Jira Workload (`18` issues per member across Sprints 1–4):**

| Package | SRS Subsystem | Primary Owner | Secondary / Paired Work | Paired Frontend Routes |
| --- | --- | --- | --- | --- |
| `identity` (Auth, Security, Privacy) | User & Identity + Shared Security + Privacy/Audit | **Obssa Degefu** (`ART-1`, `ART-120`, `ART-108`, `ART-97..99`, `ART-115`) | — | `(auth)/*`, `(workspace)/dashboard` |
| `identity` (Onboarding) & `admin` (Governance) | Artist/Curator Onboarding & Institutions + API Contracts | **Dagimawi Ephrem** (`ART-2`, `ART-7`, `ART-119`) | — | `(workspace)/apply`, `/artists/[id]`, `(workspace)/dashboard` |
| `artwork` + `exhibition` | Artwork Catalog, Media Storage & Exhibitions | **Natanim Ketsela** (`ART-3`, `ART-6`, `ART-102`, `ART-104`, `ART-105`) | — | `(workspace)/studio`, `/artworks/[id]`, `/exhibitions`, `/exhibitions/[id]/room` |
| `sales` + `communication` (Messaging) + `trust` (Reviews) | Direct Sales, Commissions, Internal Messaging & Transaction Reviews | **Abelmekuria357** (`ART-4`, `ART-10`, `ART-80..82`, `ART-117`, `ART-114`, `ART-118`) | — | `(workspace)/messages`, `/artworks/[id]` |
| `auction` + `trust` (Moderation) | Auctions, Idempotency/Locking, Reporting/Moderation & Operations QA | **Biruktawit Asebelign** (`ART-5`, `ART-83..86`, `ART-100`, `ART-103`, `ART-110`, `ART-111`, `ART-113`) | — | `/auctions`, `/auctions/[id]`, `(workspace)/dashboard` |
| `discovery` + `communication` (Notifications) | Search, Python AI Discovery, Notifications & Deployment | **Aaronabiyu07** (`ART-8` unified, `ART-92..96`, `ART-101`, `ART-106`, `ART-107`, `ART-109`, `ART-112`) | — | `/`, `/explore`, `(workspace)/feed`, `(workspace)/dashboard` |
| `common` (Shared Foundation) | Shared Security, Validation, Errors, Health, External Ports | **All members** (shared ownership) | — | all routes (cross-cutting) |

- **`common/` owns the cross-cutting concerns** required by every module:
  `SecurityConfig` (JWT HttpOnly cookies, BCrypt, Google OAuth2, role checks),
  `GlobalExceptionHandler` + `ApiError` + `DomainException` (stable error codes),
  Bean Validation on request DTOs, `HealthController`, and external adapter ports
  (`MediaStoragePort`, SMTP/SMS ports). Modules may depend on `common`; `common`
  never depends on a business module.
- **`admin/` owns the audit trail** — audit events are recorded via `common`'s
  audit port and persisted by `admin`.

## 3. Cross-Cutting Engineering Guarantees

- **Same-Origin Authentication & Cookies (`ART-16`, `ART-18`):** Next.js proxies `/api/*` via [route.ts](../../frontend/src/app/api/%5B...path%5D/route.ts) at request time using `BACKEND_INTERNAL_URL`, keeping `HttpOnly` JWT access/refresh cookies same-origin in the browser.
- **Commercial Exclusivity (`FR-OPS-004`, `ART-50`, `ART-100`):** Reservations, commission agreements, auction bids, and Buy-Now flows execute inside `@Transactional` methods backed by PostgreSQL `PESSIMISTIC_WRITE` row locks (`SELECT ... FOR UPDATE`) and `idempotency_keys`.
- **Conflict-Free Parallel Schema Evolution (`ART-104`):** `spring.flyway.out-of-order=true` is enabled; every new migration uses UTC timestamp naming (`V<YYYYMMDDHHmm>__ART_<ticket>_<desc>.sql`).
- **Non-Blocking Discovery (`ART-106`):** `discovery/` sits behind `X-Internal-Token` with a 2.5s client timeout (`PythonDiscoveryClient.java`). Marketplace browse, search, and listings fall back to PostgreSQL queries if `discovery/` is unavailable.

## 4. Build & Local Startup

See [Local Setup & Verification Guide](setup.md) for environment files, Docker/non-Docker startup, and verification commands. Backend build: `cd backend && ./mvnw spring-boot:run` (or `mvnw.cmd` on Windows).
