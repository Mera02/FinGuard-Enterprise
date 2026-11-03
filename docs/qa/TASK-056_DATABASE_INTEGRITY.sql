
-- FinGuard Enterprise
-- TASK-056: Database Integrity Verification
-- Read-only verification.
-- Does not modify application data.

BEGIN TRANSACTION READ ONLY;

-- 1. Database schema constraints

SELECT
    conrelid::regclass AS table_name,
    conname AS constraint_name,
    CASE contype
        WHEN 'p' THEN 'PRIMARY KEY'
        WHEN 'f' THEN 'FOREIGN KEY'
        WHEN 'u' THEN 'UNIQUE'
        WHEN 'c' THEN 'CHECK'
        ELSE contype::text
    END AS constraint_type
FROM pg_constraint
WHERE connamespace = 'finguard'::regnamespace
ORDER BY table_name, constraint_type, constraint_name;

-- 2. Relationship, duplicate and consistency checks

WITH checks AS (

    SELECT
        'Duplicate completed evaluations' AS check_name,
        COUNT(*)::bigint AS violations
    FROM (
        SELECT transaction_id
        FROM finguard.fraud_evaluation
        GROUP BY transaction_id
        HAVING COUNT(*) > 1
    ) d

    UNION ALL

    SELECT
        'Duplicate alerts per evaluation',
        COUNT(*)::bigint
    FROM (
        SELECT evaluation_id
        FROM finguard.fraud_alert
        GROUP BY evaluation_id
        HAVING COUNT(*) > 1
    ) d

    UNION ALL

    SELECT
        'Duplicate investigations per alert',
        COUNT(*)::bigint
    FROM (
        SELECT originating_alert_id
        FROM finguard.investigation
        GROUP BY originating_alert_id
        HAVING COUNT(*) > 1
    ) d

    UNION ALL

    SELECT
        'Duplicate rule results',
        COUNT(*)::bigint
    FROM (
        SELECT evaluation_id, rule_identifier
        FROM finguard.rule_evaluation
        GROUP BY evaluation_id, rule_identifier
        HAVING COUNT(*) > 1
    ) d

    UNION ALL

    SELECT
        'Evaluations without exactly 3 rule results',
        COUNT(*)::bigint
    FROM finguard.fraud_evaluation e
    LEFT JOIN finguard.rule_evaluation r
        ON r.evaluation_id = e.id
    GROUP BY e.id
    HAVING COUNT(r.id) <> 3

    UNION ALL

    SELECT
        'Evaluations without parent transaction',
        COUNT(*)::bigint
    FROM finguard.fraud_evaluation e
    LEFT JOIN finguard.synthetic_transaction t
        ON t.id = e.transaction_id
    WHERE t.id IS NULL

    UNION ALL

    SELECT
        'Alerts without parent evaluation',
        COUNT(*)::bigint
    FROM finguard.fraud_alert a
    LEFT JOIN finguard.fraud_evaluation e
        ON e.id = a.evaluation_id
    WHERE e.id IS NULL

    UNION ALL

    SELECT
        'Investigations without parent alert',
        COUNT(*)::bigint
    FROM finguard.investigation i
    LEFT JOIN finguard.fraud_alert a
        ON a.id = i.originating_alert_id
    WHERE a.id IS NULL

    UNION ALL

    SELECT
        'Risk scores outside 0-100',
        COUNT(*)::bigint
    FROM finguard.fraud_evaluation
    WHERE risk_score < 0
       OR risk_score > 100

    UNION ALL

    SELECT
        'Incorrect risk classifications',
        COUNT(*)::bigint
    FROM finguard.fraud_evaluation
    WHERE risk_category_code <>
        CASE
            WHEN risk_score < 30 THEN 'LOW'
            WHEN risk_score < 60 THEN 'MEDIUM'
            ELSE 'HIGH'
        END

    UNION ALL

    SELECT
        'Alerts below qualifying threshold',
        COUNT(*)::bigint
    FROM finguard.fraud_alert a
    JOIN finguard.fraud_evaluation e
        ON e.id = a.evaluation_id
    WHERE e.risk_score < 50

    UNION ALL

    SELECT
        'Qualifying evaluations without alert',
        COUNT(*)::bigint
    FROM finguard.fraud_evaluation e
    LEFT JOIN finguard.fraud_alert a
        ON a.evaluation_id = e.id
    WHERE e.risk_score >= 50
      AND a.id IS NULL
)

SELECT
    check_name,
    violations,
    CASE
        WHEN violations = 0 THEN 'PASS'
        ELSE 'REVIEW'
    END AS result
FROM checks
ORDER BY check_name;

-- 3. Current persisted data summary

SELECT
    (SELECT COUNT(*)
     FROM finguard.synthetic_transaction)
        AS transactions,

    (SELECT COUNT(*)
     FROM finguard.fraud_evaluation)
        AS evaluations,

    (SELECT COUNT(*)
     FROM finguard.rule_evaluation)
        AS rule_results,

    (SELECT COUNT(*)
     FROM finguard.fraud_alert)
        AS alerts,

    (SELECT COUNT(*)
     FROM finguard.investigation)
        AS investigations,

    (SELECT COUNT(*)
     FROM finguard.audit_event)
        AS audit_events;

COMMIT;
