# ArtCenter Technical & Product Decision Log

## Finalized Architecture & Stack Decisions

| Area | Decision | Rationale |
|---|---|---|
| **Architectural Style** | Spring Boot Modular Monolith + separate Python Discovery service | Preserves single-DB ACID transactions for bidding/reservations while isolating ML/image similarity (`SRS §3.2`). |
| **Design System** | Unified **Atelier** (light) + **Nocturne** (dark) with selective **Chroma** adaptations | Preserves existing design tokens (`--paper`, `--ink`, `--accent`, etc.) across one maintainable component set. |
| **3D Exhibition** | Retained (`three` dynamic client component) alongside 2D exhibitions | Preserves the existing interactive Three.js room without bloating initial marketplace bundles. |
| **Verification & Auth** | Email verification + **mandatory SMS OTP** (`ART-15`); Email/Password + **Google OAuth2** (`ART-23`); Apple Sign-In dropped | Prevents multi-account abuse/scammers per PM direction while staying within free-tier academic constraints. |
| **Language** | English-only UI (preserving `Noto Serif Ethiopic` font support for user content) | Avoids i18n overhead in a 21-day schedule while supporting Amharic titles/bios cleanly. |
| **Frontend Stack** | Next.js 16 (App Router), React 19, TypeScript (strict), Node 24, `npm`, Tailwind CSS v4, `react-hook-form` + `zod`, `@tanstack/react-query` | Zero redesign migration path from static HTML + Tailwind prototypes. |
| **Backend Stack** | Java 21 LTS, Spring Boot 3.5.x, Maven (`mvnw`), Spring Data JPA, Flyway, Spring Security (`HttpOnly` JWT cookies + BCrypt), Springdoc OpenAPI v2, Testcontainers | Maximum stability, mature tooling, and real PostgreSQL lock testing. |
| **Database** | PostgreSQL 17 (`postgres:17-alpine` in Docker Compose) | Certified Flyway/Hibernate compatibility and strong transactional guarantees. |
| **Discovery Service** | Python 3.12 + FastAPI + Pydantic v2 behind `X-Internal-Token` with PostgreSQL fallback | Lightweight CPU-friendly baseline; non-blocking if service is down. |
| **External Services** | Cloudinary (`MediaStoragePort` + local fallback), Mailpit (dev) / Brevo SMTP (demo), `SmsSenderPort` (console dev / AfroMessage live) | Zero-cost local dev without blocking on live vendor credentials. |
| **External Media Storage** | **Cloudinary** (`CloudinaryMediaStorageAdapter` via `MediaStoragePort`, `artcenter.storage.provider=cloudinary`; local fallback `LocalMediaStorageAdapter` for dev) | Decided provider for artwork/supporting-file media (ART-37, FR-AWK-005). Cloudinary's `authenticated` delivery type keeps private/draft media non-public by default. **Supabase Storage deferred** — the `MediaStoragePort` abstraction + `@ConditionalOnProperty` selector keep the provider pluggable. Credentials via `CLOUDINARY_CLOUD_NAME` / `CLOUDINARY_API_KEY` / `CLOUDINARY_API_SECRET` env vars, never committed. 10 MB per-file cap (Cloudinary plan limit). |
---

## Pending Consistency Refinements (`ART-118`)

Record team resolutions here before implementing the affected edge cases:

1. **Independent role suspension:** Effect of suspending one professional role (e.g., Artist) on other active roles (e.g., Curator) on the same account. *(Baseline: `FR-ART-006` isolates artist suspension from general user login.)*
2. **Inquiries on reserved artworks:** Whether inquiries remain allowed for `Reserved` artworks with a clear UI notice preventing conflicting commitments.
3. **Unresolved commissions on suspension/deactivation:** Handling in-progress commission agreements when either participant's account/role is suspended.
4. **Auction outage recovery rules (`FR-OPS-005`):** Exact extension duration and admin approval rules after an outage.
5. **Curator reassignment on active exhibitions:** Continuity and institutional fallback when an assigned curator is suspended or replaced.
6. **Direct-link access (`Public`/`Unlisted`/`Private`):** Token/link revocation behavior for unlisted/private items.
7. **Historical reviews on deleted/anonymized accounts:** Display rules (e.g., `"Deleted User"`) preserving completed transaction ratings.
8. **Data retention boundaries (`FR-OPS-001`):** Explicit list of retained transactional/audit records communicated when deletion is requested.
