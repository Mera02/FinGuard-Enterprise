# FinGuard Enterprise — PostgreSQL Database Artifacts

**TASK-011 reviewed draft — NOT EXECUTED.** All scripts require explicit authorization before any database initialization or migration in TASK-012. No destructive default procedure is included.

## Source and scope

- Based on the saved original STEP 12 schema and index SQL, reconciled against the later, higher-priority P00 Development Handoff Summary, SCHEMA-01.
- Exactly 9 approved tables in the `finguard` schema; no extra entity.
- 9 PKs, 9 FKs, 5 non-PK UNIQUE constraints (2 original + 3 SCHEMA-01), 13 CHECK constraints.
- 9 explicit secondary indexes (12 original minus 3 redundant single-column indexes). PostgreSQL creates additional indexes for PK/UNIQUE constraints automatically.
- Single-role user representation retained. No invented fraud thresholds or investigation states.

## Files and intended order — not yet authorized to execute

1. **Optional:** `bootstrap/00_create_database_optional.sql`, outside transactions and only if the target isolated database does not exist. Verify PostgreSQL **17 on port 5433**, database name, account privileges, and authorization.
2. `migrations/001_create_finguard_schema.sql` — DDL migration, one transaction.
3. `migrations/002_create_indexes.sql` — index migration, one transaction.
4. `verification/003_verify_schema_read_only.sql` — read-only structure inventory, after migrations.
5. **Optional:** `verification/004_smoke_test_rollback.sql` — newly authored controlled duplicate rejection checks, rollback-only. Must be reviewed separately and run only on isolated dev database.

## Mandatory decision reconciliation

SCHEMA-01 from P00 explicitly approves one completed evaluation per transaction, at most one alert per evaluation, and at most one investigation per originating alert. Therefore `001` includes:

- `uq_fraud_evaluation_transaction` on `fraud_evaluation(transaction_id)`
- `uq_fraud_alert_evaluation` on `fraud_alert(evaluation_id)`
- `uq_investigation_originating_alert` on `investigation(originating_alert_id)`

The associated three previously proposed indexes are removed from `002` because UNIQUE creates suitable B-tree indexes automatically. All other original SQL table columns, keys, checks, types and foreign-key restrictions are preserved.

## Execution safeguards for TASK-012

- Obtain **explicit migration authorization**. TASK-011 itself does not execute SQL.
- Verify target is isolated PostgreSQL 17 instance **port 5433**, not existing PostgreSQL 18 on port 5432.
- Verify correct database, role privileges, intended schema, and absence of existing conflicting objects.
- Never run against production or an existing unrelated database.
- Treat bootstrap as optional and never run destructive SQL by default.
- Review remaining DA-01–DA-16 assumptions against the approved handoff before execution; where final approval is missing, hold execution.
- Review verification and smoke test scripts before running; the new smoke test is *not* the original full STEP 12 artifact.
- Record execution results only after actually running the scripts in TASK-012/013.

**Status:** TASK-011 artifacts prepared/reconciled; execution **NOT APPROVED**, migrations **NOT EXECUTED**.
