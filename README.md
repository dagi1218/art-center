# ArtCenter

**Digital Art Marketplace & Exhibition Platform** connecting visual artists, buyers, collectors, curators, galleries, and institutions.

---

## 1. Approved Technology Stack

| Layer | Technology & Version | Purpose in ArtCenter |
| --- | --- | --- |
| **Frontend** | **Next.js 16** (App Router, Turbopack), **React 19**, **TypeScript 5.9 (strict)**, **Tailwind CSS v4**, `react-hook-form` + `zod`, `@tanstack/react-query`, **Three.js** | Role-based web UI preserving the unified **Atelier (light)** / **Nocturne (dark)** design system + 3D exhibition room |
| **Core Backend** | **Java 21 LTS**, **Spring Boot 3.5.16**, Maven (`mvnw`), Spring Data JPA, Spring Security (`HttpOnly` JWT cookies + BCrypt + Google OAuth2), Springdoc OpenAPI `2.8.17` | Modular monolith organizing all 9 SRS subsystems under single-DB ACID transactions |
| **Database & Migrations** | **PostgreSQL 17**, **Flyway** (`out-of-order: true`), **Testcontainers** | Primary structured store, pessimistic locking (`SELECT ... FOR UPDATE`), conflict-free team migrations |
| **AI Discovery Component** | **Python 3.12+**, **FastAPI**, **Pydantic v2**, Pillow, NumPy, `pytest`, `ruff` | Isolated recommendation ranking & visual similarity service behind `X-Internal-Token` (non-blocking fallback in `backend/`) |
| **External Service Adapters** | **Cloudinary** (`local` fallback), **Mailpit** (dev) / **Brevo SMTP** (demo), **AfroMessage** (`console` OTP log in dev) | Swappable port adapters so local dev works with zero paid keys |

---

## 2. Repository Structure & Documentation Map

```text
art-center/
├── frontend/                   # Next.js 16 App Router UI + /api/* runtime proxy
├── backend/                    # Spring Boot 3.5 modular monolith (9 subsystem packages)
├── discovery/                  # Python FastAPI discovery & similarity service
├── docs/
│   ├── setup.md                    # Env files, Docker/non-Docker local startup & test commands
│   ├── architecture.md             # System topology, Jira Epic ownership & module boundary rules
│   ├── decisions.md                # Finalized stack log & pending consistency items (ART-118)
│   └── api/
│       ├── openapi.yaml            # Full REST API contract baseline across all 9 modules (ART-119)
│       ├── conventions.md          # Pagination, ApiError, cookies, ETB money, Flyway & Idempotency rules
│       ├── discovery-internal.yaml # Internal Spring Boot <-> FastAPI discovery contract (ART-106)
│       └── artcenter.postman.json  # Ready-to-import Postman collection
├── CONTRIBUTING.md             # GitHub Flow, commit format, Flyway naming & PR checklist
├── docker-compose.yml          # PostgreSQL 17 + Mailpit + Discovery + Backend + Frontend
└── .github/workflows/ci.yml    # Automated frontend, backend, and discovery checks on every PR
```

### Must-Read Guides Before Writing Code
- **Checking branch/commit/Flyway/module rules?** → [Contributing Guidelines](CONTRIBUTING.md)
- **Building frontend or backend endpoints?** → [API Conventions](docs/api/conventions.md) + [Core OpenAPI Spec](docs/api/openapi.yaml)
- **Checking who owns which module/routes?** → [Architecture & Ownership Map](docs/architecture.md)
- **Setting up your machine (with or without Docker)?** → [Local Setup & Verification Guide](docs/setup.md)

---

## 3. Prerequisites

- **Node.js 24 LTS** + `npm`
- **Java 21+** (Maven Wrapper `./mvnw` / `mvnw.cmd` is included—no global Maven needed)
- **Docker & Docker Compose** *(recommended for PostgreSQL 17 and Mailpit)*
- **Python 3.12+** *(only needed if running `discovery/` outside Docker)*

---

## 4. Quick Start (5 Minutes)

1. **Copy environment templates:**
   ```powershell
   Copy-Item .env.example .env
   Copy-Item frontend\.env.example frontend\.env.local
   Copy-Item discovery\.env.example discovery\.env
   ```
2. **Start PostgreSQL 17, Mailpit, and Python Discovery:**
   ```bash
   docker compose up -d postgres mailpit discovery
   ```
   - PostgreSQL: `localhost:5432` | Mailpit Inbox: `http://localhost:8025` | Discovery Docs: `http://localhost:8001/docs`
3. **Start the Spring Boot backend (`backend/`):**
   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run    # macOS/Linux: ./mvnw spring-boot:run
   ```
   - Health: `http://localhost:8080/api/v1/health` | Swagger UI: `http://localhost:8080/swagger-ui.html`
4. **Start the Next.js frontend (`frontend/`):**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   - Web App: `http://localhost:3000` | 3D Room: `http://localhost:3000/exhibitions/ex1/room`

### Following and activity feed (FR-DSC-008)

Authenticated users can follow public, eligible artist, curator, and institution profiles with
`POST /api/v1/accounts/{accountType}/{accountId}/follow`; `DELETE` on the same route unfollows.
`GET /api/v1/following` lists relationships and `GET /api/v1/feed` returns a page of eligible
public activity. Both list endpoints use `page` (default `0`) and `size` (default `20`, maximum
`100`). The existing `/api/v1/artists/{artistId}/follow` route remains available for compatibility.

The feed currently contains published public artwork activity from followed artists. Private,
unlisted, archived, restricted, and non-public artist activity is excluded. The backend has no
implemented exhibition activity source yet, so curator and institution follows are persisted and
listed, but do not currently contribute exhibition events to the feed.

Or run every service together in containers:
```bash
docker compose up --build
```
