# Contributing to ArtCenter

## 1. Git & Branching Workflow (`main` + `dev`)

ArtCenter uses a two-branch integration and release workflow:

- **`main`** — Protected milestone & final-submission branch. Only receives Pull Requests from `dev` once a sprint milestone is verified.
- **`dev`** — Protected daily team integration branch (default GitHub branch). All feature and bugfix PRs target `dev`.
- **Feature branches (`feat/...`, `fix/...`, `docs/...`, `chore/...`, `test/...`)** — Short-lived (1–2 days), branched from `dev` and merged back into `dev`.

### Rules
1. **Never commit or push directly to `main` or `dev`.**
2. Start every Jira task from fresh `dev`:
   ```bash
   git checkout dev
   git pull origin dev
   git checkout -b feat/ART-34-artwork-drafts
   ```
3. **Merge small, merge every 1–2 days** into `dev`. Avoid holding work on a branch for a week.
4. **Pull Request requirements (feature branch → `dev`):**
   - Base branch is **`dev`** (never `main` directly).
   - Title includes the Jira ticket key (e.g., `feat(ART-34): create draft artwork endpoint`).
   - All 3 CI jobs pass (`.github/workflows/ci.yml`: `frontend`, `backend`, `discovery`).
   - At least **1 peer review approval** before **Squash and merge** (delete branch after merging).
5. **Milestone releases (`dev` → `main`):** Repo maintainer opens a `dev` → `main` PR after end-to-end verification and uses **Create a merge commit** (not squash) so history stays in sync.

## 2. Commit Message Convention

Use Conventional Commits with the Jira issue key:
```text
feat(ART-13): add user registration endpoint
fix(ART-50): enforce pessimistic lock on bid submission
docs(ART-119): update auction endpoints in openapi.yaml
test(ART-57): add concurrent bid Testcontainers test
```

## 3. Modular Monolith Rules (`backend/`)

All 9 SRS subsystems live inside `com.artcenter.<module>`:
`identity`, `artwork`, `sales`, `auction`, `exhibition`, `discovery`, `trust`, `communication`, `admin`.

Each module uses 4 layers:
- `api/` — REST controllers & validated DTOs
- `application/` — `@Transactional` services & public module facade
- `domain/` — JPA entities, enums, domain invariants
- `infrastructure/` — Spring Data repositories & external adapters

**Strict boundary rule:** Module `A` may only depend on Module `B`'s `application/` services (or Spring `ApplicationEvent`s). **Never** inject another module's `infrastructure/` repository directly.

## 4. Database Migrations (Conflict-Free Flyway Rule)

Because six teammates create schema changes in parallel, **never name migrations `V2__`, `V3__`, etc.** Use UTC timestamps:
```text
backend/src/main/resources/db/migration/V<YYYYMMDDHHmm>__ART_<ticket>_<desc>.sql
Example:
V202612181430__ART_13_user_verification_tokens.sql
```
`spring.flyway.out-of-order=true` is enabled in `application.yml` so parallel feature branches merge without breaking teammates' local databases. Never edit a migration file that has already been merged to `dev` or `main`.

## 5. Contract-First API Changes (`ART-119`)

Before changing a REST request or response shape:
1. Check conventions in [API Conventions](docs/api/conventions.md) and update [OpenAPI Spec](docs/api/openapi.yaml).
2. Update matching TypeScript types in [api.ts](frontend/src/types/api.ts) or tag the paired frontend/backend teammate on your PR.

## 6. Secrets & Repository Hygiene

Never commit `.env`, `.env.local`, API keys, OAuth secrets, `node_modules/`, `.next/`, `target/`, `.venv/`, or uploaded media files. Always add new variable names with safe placeholder values to `.env.example` and service-specific `.env.example` files.
