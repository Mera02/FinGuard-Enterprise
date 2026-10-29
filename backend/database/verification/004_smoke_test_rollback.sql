-- FinGuard Enterprise — NEW TASK-011 draft smoke test for P00 SCHEMA-01 uniqueness.
-- This is not a verbatim reconstruction of the previously distributed STEP 12 smoke test.
-- Execute ONLY after TASK-012 migration approval, on an isolated development database.
-- Uses an explicit transaction and always ends with ROLLBACK if successful.
-- Intended validation: duplicates for each of the 3 approved UNIQUE constraints are rejected.
BEGIN;
DO $test$
DECLARE
    v_tx UUID := gen_random_uuid();
    v_eval UUID := gen_random_uuid();
    v_alert UUID := gen_random_uuid();
    v_constraint TEXT;
BEGIN
    INSERT INTO finguard.synthetic_transaction
        (id, amount, currency_code, transaction_timestamp)
    VALUES (v_tx, 10.0000, 'BAM', CURRENT_TIMESTAMP);

    INSERT INTO finguard.fraud_evaluation
        (id, transaction_id, evaluated_at, risk_score, risk_category_code)
    VALUES (v_eval, v_tx, CURRENT_TIMESTAMP, 0, 'TEST_ONLY');

    BEGIN
        INSERT INTO finguard.fraud_evaluation
            (transaction_id, evaluated_at, risk_score, risk_category_code)
        VALUES (v_tx, CURRENT_TIMESTAMP, 0, 'TEST_ONLY');
        RAISE EXCEPTION 'Expected duplicate fraud_evaluation.transaction_id rejection';
    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'uq_fraud_evaluation_transaction' THEN RAISE; END IF;
    END;

    INSERT INTO finguard.fraud_alert
        (id, evaluation_id, status_code, severity_code)
    VALUES (v_alert, v_eval, 'TEST_ONLY', 'TEST_ONLY');

    BEGIN
        INSERT INTO finguard.fraud_alert
            (evaluation_id, status_code, severity_code)
        VALUES (v_eval, 'TEST_ONLY', 'TEST_ONLY');
        RAISE EXCEPTION 'Expected duplicate fraud_alert.evaluation_id rejection';
    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'uq_fraud_alert_evaluation' THEN RAISE; END IF;
    END;

    INSERT INTO finguard.investigation
        (originating_alert_id, status_code)
    VALUES (v_alert, 'TEST_ONLY');

    BEGIN
        INSERT INTO finguard.investigation
            (originating_alert_id, status_code)
        VALUES (v_alert, 'TEST_ONLY');
        RAISE EXCEPTION 'Expected duplicate investigation.originating_alert_id rejection';
    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
        IF v_constraint <> 'uq_investigation_originating_alert' THEN RAISE; END IF;
    END;
END;
$test$;
ROLLBACK;
