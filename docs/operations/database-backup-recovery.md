# ArtCenter Database Backup and Recovery

## 1. Scope

This procedure covers the PostgreSQL database used by ArtCenter.

- Database engine: PostgreSQL 17
- Development container: `artcenter-postgres`
- Development database: `artcenter`
- Docker persistent volume: `art-center_pgdata`
- Backup format: PostgreSQL custom archive (`pg_dump -Fc`)

The PostgreSQL volume provides persistence across container restarts. It is not a substitute for an independent database backup.

## 2. Recovery objectives

Initial project targets (to be validated operationally):

| Objective | Target | Meaning |
|---|---:|---|
| RPO | 24 hours | Maximum intended data loss following a database failure |
| RTO | 4 hours | Intended time to restore database service |

These are proposed targets, not measured guarantees. Actual recovery time depends on backup size, infrastructure, network availability, and verification.

## 3. Creating a backup

From the repository's `backend` directory:

```powershell
..\scripts\backup-database.ps1
```

## 4. Restoring from a backup

From the repository's `backend` directory:

```powershell
..\scripts\restore-database.ps1 -BackupFile <path-to-backup.dump>
```

## Database Backup and Restore Test

**Test date:** 2026-12-22  
**Result:** PASS

### Backup
- Backup file: `artcenter_artcenter_20261222_212916.dump`
- Format: PostgreSQL custom archive (`pg_dump -Fc`)
- Size: 66,904 bytes
- Archive validation: Passed using `pg_restore --list`

### Restore
- Recovery database: `artcenter_recovery_test_001`
- Restore result: Successful
- Original database modified: No

### Verification

| Verification | Original database | Recovery database |
|---|---:|---:|
| Public tables | 25 | 25 |
| Flyway migrations | 22 | 22 |
| Successful migrations | 22 | 22 |

All migration records and table counts matched.

### Recovery Objectives

- Target RPO: 24 hours (proposed; not yet operationally measured).
- Target RTO: 4 hours (proposed; not yet operationally measured).
- This test validates schema and migration-history recovery on a newly initialized database. Recovery of production application records and uploaded media has not been tested.

### Remaining Operational Work

- Automate daily backups.
- Implement and test backup retention.
- Store an additional backup copy outside the database host.
- Test recovery using representative application data.
- Measure actual backup and restore durations.
