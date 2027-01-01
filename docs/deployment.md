# Environment & Deployment Packaging Guide (`ART-109`)

ArtCenter deploys as a **Spring Boot Modular Monolith** (`backend/`) paired with a **standalone Python FastAPI Discovery service** (`discovery/`), **PostgreSQL 17**, and a **Next.js 16 frontend** (`frontend/`).

---

## 1. Service Topology, Dependencies & Ports

| Service | Container / Process | Default Port | Depends On | Health Probe |
| --- | --- | --- | --- | --- |
| PostgreSQL 17 | `artcenter-postgres` | `5432` | — | `pg_isready` |
| Mailpit (dev SMTP) | `artcenter-mailpit` | `1025` (SMTP), `8025` (UI) | — | — |
| Python Discovery (FastAPI) | `artcenter-discovery` | `8001` | None (zero DB access) | `GET http://127.0.0.1:8001/health` |
| Spring Boot Modular Monolith | `artcenter-backend` | `8080` | `postgres` (healthy), `discovery` (healthy) | `GET http://127.0.0.1:8080/actuator/health` |
| Next.js App Router | `artcenter-frontend` | `3000` | `backend` (healthy) | `GET http://127.0.0.1:3000/` |

Deterministic Compose startup order:
1. `postgres` (plus `mailpit` in dev) and `discovery` start and pass healthchecks.
2. `backend` starts, runs Flyway migrations automatically, and exposes `/actuator/health`.
3. `frontend` starts and proxies `/api/*` requests to `BACKEND_INTERNAL_URL`.

---

## 2. Repeatable Local Setup (Full Container Stack)

```powershell
Copy-Item .env.example .env
docker compose up -d --build
```

Verify the running stack:
- Frontend: `http://localhost:3000`
- Backend Health (includes discovery probe): `http://localhost:8080/api/v1/health`
- Discovery OpenAPI / Health: `http://localhost:8001/health`
- Local Email Sink (Mailpit UI): `http://localhost:8025`

*(For hybrid local dev — containers only for Postgres, Mailpit, and Discovery — see [Local Setup Guide](setup.md).)*

---

## 3. Production Packaging & Zero Dev-Defaults Rule

Production deployments MUST run with `SPRING_PROFILES_ACTIVE=prod` and `DISCOVERY_ENV=prod`:

- **`application-prod.yml`**: Contains **zero** fallback passwords, tokens, or localhost origins. Every credential (`DB_PASSWORD`, `JWT_SECRET`, `DISCOVERY_INTERNAL_TOKEN`, `MAIL_*`, `CLOUDINARY_*`, `CORS_ALLOWED_ORIGINS`) must come from externalized runtime environment variables. Swagger UI / Springdoc endpoints are disabled in `prod`.
- **`ProductionConfigValidator`**: Fails backend startup immediately if `JWT_SECRET`, `DISCOVERY_INTERNAL_TOKEN`, or `DB_PASSWORD` matches any development default or uses an insufficient secret length, or if `CORS_ALLOWED_ORIGINS` contains `*`.
- **Discovery Guard**: In `DISCOVERY_ENV=prod`, `verify_internal_token` rejects the development default `dev-internal-token-change-me` (`503`).
- **Non-Root Containers**: `backend/Dockerfile`, `frontend/Dockerfile`, and `discovery/Dockerfile` execute as dedicated non-root users (`spring`, `node`, `discovery`) with `.dockerignore` files excluding `.env*`, `node_modules/`, `target/`, and `.venv/`.

### Launching with the Production Override

Prepare `.env.prod` outside version control with real secrets and run:

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

`docker-compose.prod.yml` disables `mailpit` (`dev-only` profile) and enforces `${VAR:?}` checks so Compose refuses to start if any required secret or production origin is omitted.
