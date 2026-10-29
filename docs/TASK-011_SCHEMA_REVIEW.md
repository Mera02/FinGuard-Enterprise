# TASK-011 — PostgreSQL Schema Review & Migration Checklist

**Date:** 2026-10-29  
**Phase:** P02  
**Status:** Review artifacts prepared; SQL not executed

## Reviewed baseline

- STEP 12: nine-table PostgreSQL schema; original proposed 2 non-PK UNIQUE constraints, 12 indexes.
- P00 Handoff SCHEMA-01 supersedes older unresolved cardinalities: add UNIQUE on `fraud_evaluation.transaction_id`, `fraud_alert.evaluation_id`, and `investigation.originating_alert_id`.
- All 9 tables, 9 primary keys, 9 foreign keys, 13 checks are retained.
- Revised expectation: **5 UNIQUE constraints, 9 standalone secondary indexes**. Three redundant indexes removed.
- `finguard_dev` database and `finguard` namespace follow STEP 12's proposed naming; target PostgreSQL 17/port 5433 is the established local development instance.
- No database migration framework introduced; SQL remains versioned and explicit.

## Artifacts

| File | Review outcome |
|---|---|
| `backend/database/migrations/001_create_finguard_schema.sql` | All nine original tables preserved, 3 approved UNIQUE constraints added |
| `backend/database/migrations/002_create_indexes.sql` | Three now-redundant single-column indexes omitted; nine other indexes retained |
| `backend/database/verification/003_verify_schema_read_only.sql` | Read-only checks updated for 5 UNIQUE constraints and 9 indexes |
| `backend/database/verification/004_smoke_test_rollback.sql` | New smoke test draft covers 3 duplicate-rejection cases; **not a recovered copy of the old script** |
| `backend/database/bootstrap/00_create_database_optional.sql` | Optional, never execute by default |
| `backend/database/README.md` | Initialization order and safety gates documented |

## Execution gate (not part of TASK-011)

**Do not run any SQL yet.** Before TASK-012:

1. Explicitly approve final reconciled files, outstanding DA assumptions, and migration execution.
2. Confirm isolated PostgreSQL 17 on port 5433, new intended database, credentials/privileges, and no conflicting existing objects.
3. If approved, execute optional bootstrap then `001` then `002` in that order; TASK-013 executes `003` and optional `004`, records actual findings.

**No evidence of executed SQL or a verified schema is claimed here.**
