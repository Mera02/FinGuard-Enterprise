-- FinGuard Enterprise — read-only structure verification after future authorized migration.
-- TASK-011 draft; NOT EXECUTED. Expected counts: tables=9, PK=9, FK=9, UNIQUE=5,
-- CHECK=13, standalone migration indexes=9. PostgreSQL also auto-creates constraint indexes.
SELECT current_database() AS database_name,
       current_setting('server_version') AS server_version;

SELECT COUNT(*) AS domain_table_count
FROM information_schema.tables
WHERE table_schema = 'finguard' AND table_type = 'BASE TABLE';

SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'finguard' AND table_type = 'BASE TABLE'
ORDER BY table_name;

SELECT table_name, column_name, data_type, udt_name, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'finguard'
ORDER BY table_name, ordinal_position;

SELECT cls.relname AS table_name, con.conname AS constraint_name,
       pg_get_constraintdef(con.oid) AS definition
FROM pg_catalog.pg_constraint con
JOIN pg_catalog.pg_class cls ON cls.oid = con.conrelid
JOIN pg_catalog.pg_namespace ns ON ns.oid = cls.relnamespace
WHERE ns.nspname = 'finguard'
ORDER BY table_name, constraint_name;

SELECT con.contype,
       CASE con.contype WHEN 'p' THEN 'primary_key' WHEN 'f' THEN 'foreign_key'
            WHEN 'u' THEN 'unique' WHEN 'c' THEN 'check' ELSE 'other' END AS constraint_type,
       COUNT(*) AS constraint_count
FROM pg_catalog.pg_constraint con
JOIN pg_catalog.pg_class cls ON cls.oid = con.conrelid
JOIN pg_catalog.pg_namespace ns ON ns.oid = cls.relnamespace
WHERE ns.nspname = 'finguard'
GROUP BY con.contype ORDER BY con.contype;

SELECT con.conname AS approved_uniqueness_constraint,
       pg_get_constraintdef(con.oid) AS definition
FROM pg_catalog.pg_constraint con
JOIN pg_catalog.pg_class cls ON cls.oid = con.conrelid
JOIN pg_catalog.pg_namespace ns ON ns.oid = cls.relnamespace
WHERE ns.nspname = 'finguard'
  AND con.contype = 'u'
  AND con.conname IN ('uq_fraud_evaluation_transaction',
                     'uq_fraud_alert_evaluation',
                     'uq_investigation_originating_alert')
ORDER BY con.conname;

SELECT tablename, indexname, indexdef
FROM pg_catalog.pg_indexes
WHERE schemaname = 'finguard'
ORDER BY tablename, indexname;

SELECT COUNT(*) AS standalone_migration_index_count
FROM pg_catalog.pg_indexes
WHERE schemaname = 'finguard' AND indexname LIKE 'idx_%';
