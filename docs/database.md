# Database Operations (ART-12)

PostgreSQL 17 is ArtCenter's primary store. **Flyway owns all schema changes**; Hibernate only validates (`ddl-auto: validate`). Schema is never mutated by JPA.

## 1. Configuration by environment

| Profile | Datasource | Flyway | Schema owner |
|---|---|---|---|
| `dev` (default) | `jdbc:postgresql://localhost:5432/artcenter` | enabled, `out-of-order: true` | Flyway |
| `test` | H2 in-memory (`MODE=PostgreSQL`) | disabled | JPA `create-drop` |
| `prod` | PostgreSQL via env vars | enabled | Flyway |

Connection values use env vars with local-dev defaults in `application.yml`: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults: `jdbc:postgresql://localhost:5432/artcenter`, `artcenter`, `artcenter_dev_password`). **Defaults are local-dev only** — set real values in any shared/deployed environment. Never commit credentials; `.env*` is git-ignored (`.env.example` is kept). The profile comes from `SPRING_PROFILES_ACTIVE` (default `dev`); Docker Compose passes the DB env vars to the backend container.

## 2. Initialization

1. Start PostgreSQL and supporting infrastructure:

   ```bash
   docker compose up -d postgres mailpit discovery
   ```

   Container `artcenter-postgres` runs PostgreSQL 17; data persists in the `pgdata` volume.

2. Start the backend:

   ```bash
   cd backend
   ./mvnw spring-boot:run
   ```

   Flyway applies all migrations, then Hibernate runs `ddl-auto: validate`. A schema mismatch causes application startup to fail during JPA initialization. Fix schema drift with a new migration, never with `ddl-auto: update`.

3. Verify migration state:

   ```powershell
   docker exec artcenter-postgres psql -U artcenter -d artcenter -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
   ```

   Every row must have `success = t` (currently 10 migrations, latest `202612191500`).

## 3. Schema changes

- New migration file: `V<YYYYMMDDHHmm>__ART_<ticket>_<desc>.sql` (e.g. `V202612191500__ART_3_artwork_draft_fields.sql`). The initial migration is `V1__init.sql` — don't rename it.
- `out-of-order: true` is enabled for parallel branches. Flyway logs `OutOfOrder mode is active ... may not be reproducible` on startup — this is expected.
- Never edit a migration already merged to `dev` or `main`; checksum validation can fail at startup.
- Schema is never changed through `ddl-auto`.

## 4. Backup and restore

### Backup (custom format)

```bash
docker exec artcenter-postgres pg_dump -U artcenter -d artcenter \
  --format=custom --file=/tmp/artcenter.dump

docker cp artcenter-postgres:/tmp/artcenter.dump ./backups/
```

Create the local backup directory before running the commands:

```powershell
New-Item -ItemType Directory -Force -Path backups | Out-Null
```

### Backup (plain SQL)

```bash
docker exec artcenter-postgres pg_dump -U artcenter -d artcenter > backup.sql
```

### Restore (custom format)

```bash
docker cp ./backups/artcenter.dump artcenter-postgres:/tmp/artcenter.dump

docker exec artcenter-postgres pg_restore -U artcenter -d artcenter \
  --clean --if-exists /tmp/artcenter.dump
```

### Restore (plain SQL)

```bash
docker exec -i artcenter-postgres psql -U artcenter -d artcenter < backup.sql
```

Dumps include `flyway_schema_history`, so a restored database retains its migration state. Restore into a **fresh database** rather than over a live one. The `--clean` option removes existing database objects, so verify the target database before restoring.

## 5. Migration failure recovery

- Never delete `flyway_schema_history`, manually edit a migration checksum, or use `flyway repair` to mask a structural incompatibility.
- On failure: read the error, preserve the database state and logs, and fix forward with a new migration (preferred), or restore from the last backup and re-apply.
- Application rollback is not database rollback. Plan schema changes to remain backward-compatible for at least one release.

## 6. Test database

`application-test.yml` uses H2 in-memory (`MODE=PostgreSQL`, `DATABASE_TO_LOWER=TRUE`, `DEFAULT_NULL_ORDERING=HIGH`), Flyway disabled, and `ddl-auto: create-drop`.

**Migrations are not executed in tests.** Correctness is verified manually on PostgreSQL 17; H2 tests exercise the JPA mappings. A Testcontainers migration test is a future enhancement.
