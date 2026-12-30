# ArtCenter Local Setup & Verification Guide

## 1. Environment Files & Where They Load

Different runtimes load environment variables differently—keep these locations straight:

| File | Loaded Automatically By | Notes |
| --- | --- | --- |
| Root `.env` (copy from `.env.example`) | **Docker Compose** (`docker compose up`) | Holds shared DB, SMTP, OAuth, Discovery, and port settings |
| `frontend/.env.local` (copy from `frontend/.env.example`) | **Next.js** (`npm run dev` / `npm start`) | Sets `NEXT_PUBLIC_APP_URL` and runtime `BACKEND_INTERNAL_URL` |
| `discovery/.env` (copy from `discovery/.env.example`) | **FastAPI Pydantic Settings** (`uvicorn`) | Sets `DISCOVERY_INTERNAL_TOKEN` and `DISCOVERY_ENV` |
| `backend/.env` (copy from `backend/.env.example`) | Reference for IDE Run Configs / shell exports | **Spring Boot does not auto-read `.env` files outside Docker Compose.** Export them in PowerShell/bash or paste them into IntelliJ/VS Code run configuration env vars if overriding defaults |

Create local env copies first:
```powershell
Copy-Item .env.example .env
Copy-Item frontend\.env.example frontend\.env.local
Copy-Item discovery\.env.example discovery\.env
```

---

## 2. Mode A — Hybrid Docker Infrastructure (Recommended for Daily Work)

Run PostgreSQL 17, Mailpit, and Python Discovery in Docker while running Spring Boot and Next.js locally for fast hot-reload:

1. Start supporting containers:
   ```bash
   docker compose up -d postgres mailpit discovery
   ```
   - PostgreSQL 17: `localhost:5432` (`db: artcenter`, `user: artcenter`, `password: artcenter_dev_password`)
   - Mailpit Web Inbox (catches verification/notification emails): `http://localhost:8025`
   - Discovery FastAPI Docs: `http://localhost:8001/docs`

2. Start **Spring Boot** (`backend/`):
   ```powershell
   Set-Location backend
   .\mvnw.cmd spring-boot:run    # macOS/Linux: ./mvnw spring-boot:run
   ```
   - Flyway automatically runs `V1__init.sql` (and any newer migrations) on startup.
   - Swagger UI: `http://localhost:8080/swagger-ui.html`
   - Health check: `http://localhost:8080/api/v1/health`

3. Start **Next.js** (`frontend/`):
   ```powershell
   Set-Location frontend
   npm install
   npm run dev
   ```
   - Web App: `http://localhost:3000`
   - 3D Exhibition Room: `http://localhost:3000/exhibitions/ex1/room`

---

## 3. Mode B — Without Docker

### Option B1: Local PostgreSQL 17 installed
Ensure a PostgreSQL 17 database named `artcenter` exists on `localhost:5432` matching `backend/src/main/resources/application.yml` defaults, then run each service:
1. **Discovery (`discovery/`):**
   ```powershell
   Set-Location discovery
   python -m venv .venv
   .\.venv\Scripts\Activate.ps1
   pip install -e ".[dev]"
   uvicorn app.main:app --reload --port 8001
   ```
2. **Backend (`backend/`):** `.\mvnw.cmd spring-boot:run`
3. **Frontend (`frontend/`):** `npm run dev`

### Option B2: Quick In-Memory H2 Backend Probe (No PostgreSQL Needed)
To boot Spring Boot against H2 (`application-test.yml`) purely for controller/proxy smoke testing:
```powershell
Set-Location backend
$env:JAVA_HOME = "C:\Program Files\Java\jdk-23"   # set to your JDK 21+ path
$env:SPRING_PROFILES_ACTIVE = "test"
.\mvnw.cmd spring-boot:test-run
```
*(H2 runs on port `8080` in-memory with Flyway disabled; do not use H2 to verify PostgreSQL SQL syntax.)*

---

## 4. Verification & Quality Checks (Must Pass Before Opening a PR)

- **Frontend (`frontend/`):**
  ```bash
  npm run lint && npm run typecheck && npm run build
  ```
- **Backend (`backend/`):**
  ```powershell
  .\mvnw.cmd test               # macOS/Linux: ./mvnw test
  ```
- **Discovery (`discovery/`):**
  ```bash
  ruff check app tests && pytest -v
  ```

---

## 5. Switching External Providers for Demo / Production

- **Media Storage (`ART-105`):** Set `MEDIA_STORAGE_PROVIDER=cloudinary` plus `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`.
- **Email via Brevo SMTP (`ART-107`):** Set `MAIL_PROVIDER=smtp`, `MAIL_HOST=smtp-relay.brevo.com`, `MAIL_PORT=587`, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true`, `MAIL_USERNAME`, `MAIL_PASSWORD`, and `MAIL_FROM` (or set `MAIL_PROVIDER=console` for offline testing). See **[External Email Delivery](email.md)** for full provider setup and template details.
- **SMS OTP via AfroMessage (`ART-15`):** Set `SMS_PROVIDER=afromessage` and supply `AFROMESSAGE_API_KEY` and `AFROMESSAGE_SENDER_ID` (keep `console` locally so OTP codes print in backend logs).
- **Google Sign-In (`ART-23`):** Supply `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`. Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google`. Start sign-in at `/oauth2/authorization/google`. Placeholder values are treated as unconfigured and cannot establish a session.
- **Session expiry (`ART-18`):** `JWT_ACCESS_EXPIRATION_MINUTES` (default 15) and `JWT_REFRESH_EXPIRATION_DAYS` (default 7) control access and refresh cookie lifetimes. Renew with `POST /api/v1/auth/refresh`; end the session with `POST /api/v1/auth/logout`.
- **Password recovery (`ART-19`):** `PASSWORD_RESET_TOKEN_EXPIRATION_MINUTES` (default 30) and `PASSWORD_RESET_MAX_PER_HOUR` (default 5) control reset-token lifetime and request rate. `POST /api/v1/auth/password/forgot` always returns `202` for a valid email. The reset link uses `{FRONTEND_APP_URL}/reset-password?token=...`; the API consumes the token in the JSON body of `POST /api/v1/auth/password/reset`.
- **Auction winner deadlines:** `AUCTION_WINNER_RESPONSE_DEADLINE_HOURS` (default 48) configures the bidder's accept/decline window; `AUCTION_PAYMENT_REPORT_DEADLINE_HOURS` (default 72) configures the payment self-report window after acceptance. The computed timestamps are stored with each offer so later configuration changes do not alter existing deadlines. ArtCenter records bidder/artist reports and notifications but does not process or verify payments. Fallback offers are created only for bids meeting the auction reserve price.
---

## 6. Database Operations

For schema migration workflow, database initialization, backup/restore, migration failure recovery, and credential handling, see the dedicated guide:

- **[Database Operations](database.md)** — Flyway migration discipline, `pg_dump`/`pg_restore` backup & restore, out-of-order migration warning, and the `ddl-auto: validate` gate.
