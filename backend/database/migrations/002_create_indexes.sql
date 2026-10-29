-- FinGuard Enterprise — STEP 12 indexes reconciled with P00 SCHEMA-01.
-- TASK-011 REVIEW DRAFT. Do NOT execute before separate authorization (TASK-012).
-- 9 standalone indexes; the 3 removed standalone indexes are superseded by UNIQUE indexes:
--   idx_fraud_evaluation_transaction_id -> uq_fraud_evaluation_transaction
--   idx_fraud_alert_evaluation_id -> uq_fraud_alert_evaluation
--   idx_investigation_originating_alert_id -> uq_investigation_originating_alert
BEGIN;

-- uq_rule_evaluation_evaluation_rule already indexes (evaluation_id, rule_identifier).
CREATE INDEX idx_investigation_note_investigation_id
ON finguard.investigation_note (investigation_id);

CREATE INDEX idx_investigation_note_author_user_id
ON finguard.investigation_note (author_user_id);

CREATE INDEX idx_investigation_decision_investigation_time
ON finguard.investigation_decision_entry (investigation_id, occurred_at DESC);

CREATE INDEX idx_investigation_decision_actor_user_id
ON finguard.investigation_decision_entry (actor_user_id);

CREATE INDEX idx_audit_event_actor_user_id
ON finguard.audit_event (actor_user_id);

CREATE INDEX idx_synthetic_transaction_timestamp
ON finguard.synthetic_transaction (transaction_timestamp DESC);

CREATE INDEX idx_fraud_alert_created_at
ON finguard.fraud_alert (created_at DESC);

CREATE INDEX idx_investigation_created_at
ON finguard.investigation (created_at DESC);

CREATE INDEX idx_audit_event_occurred_at
ON finguard.audit_event (occurred_at DESC);

COMMIT;
