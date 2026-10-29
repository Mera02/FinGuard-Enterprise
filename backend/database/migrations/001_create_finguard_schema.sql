-- FinGuard Enterprise — STEP 12 schema reconciled with approved P00 SCHEMA-01.
-- TASK-011 REVIEW DRAFT. Do NOT execute before separate migration authorization (TASK-012).
-- 9 tables, 9 primary keys, 9 foreign keys, 5 non-PK UNIQUE constraints, 13 CHECK constraints.
BEGIN;

CREATE SCHEMA IF NOT EXISTS finguard;

CREATE TABLE finguard.user_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    login_identifier TEXT NOT NULL,
    password_verifier TEXT NOT NULL,
    role_code TEXT NOT NULL,
    eligibility_code TEXT,
    CONSTRAINT uq_user_account_login_identifier UNIQUE (login_identifier),
    CONSTRAINT ck_user_account_login_not_blank CHECK (btrim(login_identifier) <> ''),
    CONSTRAINT ck_user_account_verifier_not_blank CHECK (btrim(password_verifier) <> ''),
    CONSTRAINT ck_user_account_role_code CHECK (
        role_code IN ('ADMINISTRATOR', 'FRAUD_ANALYST', 'SUPERVISOR')
    )
);

CREATE TABLE finguard.synthetic_transaction (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_account_identifier TEXT,
    destination_account_identifier TEXT,
    amount NUMERIC(20,4) NOT NULL,
    currency_code TEXT NOT NULL,
    transaction_timestamp TIMESTAMPTZ NOT NULL,
    transaction_type TEXT,
    transaction_metadata JSONB,
    CONSTRAINT ck_synthetic_transaction_currency_not_blank
        CHECK (btrim(currency_code) <> '')
);

CREATE TABLE finguard.fraud_evaluation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL,
    evaluated_at TIMESTAMPTZ NOT NULL,
    risk_score NUMERIC(12,4) NOT NULL,
    risk_category_code TEXT NOT NULL,
    risk_explanation TEXT,
    -- P00 SCHEMA-01: one completed evaluation per transaction.
    CONSTRAINT uq_fraud_evaluation_transaction UNIQUE (transaction_id),
    CONSTRAINT ck_fraud_evaluation_category_not_blank
        CHECK (btrim(risk_category_code) <> ''),
    CONSTRAINT fk_fraud_evaluation_transaction
        FOREIGN KEY (transaction_id)
        REFERENCES finguard.synthetic_transaction(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.rule_evaluation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    evaluation_id UUID NOT NULL,
    rule_identifier TEXT NOT NULL,
    triggered BOOLEAN NOT NULL,
    explanation TEXT,
    score_contribution NUMERIC(12,4),
    CONSTRAINT uq_rule_evaluation_evaluation_rule
        UNIQUE (evaluation_id, rule_identifier),
    CONSTRAINT ck_rule_evaluation_identifier_not_blank
        CHECK (btrim(rule_identifier) <> ''),
    CONSTRAINT ck_rule_evaluation_triggered_explanation
        CHECK (NOT triggered OR (
            explanation IS NOT NULL AND btrim(explanation) <> ''
        )),
    CONSTRAINT fk_rule_evaluation_evaluation
        FOREIGN KEY (evaluation_id)
        REFERENCES finguard.fraud_evaluation(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.fraud_alert (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    evaluation_id UUID NOT NULL,
    status_code TEXT NOT NULL,
    severity_code TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- P00 SCHEMA-01: at most one alert per evaluation.
    CONSTRAINT uq_fraud_alert_evaluation UNIQUE (evaluation_id),
    CONSTRAINT ck_fraud_alert_status_not_blank
        CHECK (btrim(status_code) <> ''),
    CONSTRAINT ck_fraud_alert_severity_not_blank
        CHECK (btrim(severity_code) <> ''),
    CONSTRAINT fk_fraud_alert_evaluation
        FOREIGN KEY (evaluation_id)
        REFERENCES finguard.fraud_evaluation(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.investigation (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    originating_alert_id UUID NOT NULL,
    status_code TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ,
    -- P00 SCHEMA-01: at most one investigation per originating alert.
    CONSTRAINT uq_investigation_originating_alert UNIQUE (originating_alert_id),
    CONSTRAINT ck_investigation_status_not_blank
        CHECK (btrim(status_code) <> ''),
    CONSTRAINT fk_investigation_originating_alert
        FOREIGN KEY (originating_alert_id)
        REFERENCES finguard.fraud_alert(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.investigation_note (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    investigation_id UUID NOT NULL,
    author_user_id UUID NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_investigation_note_content_not_blank
        CHECK (btrim(content) <> ''),
    CONSTRAINT fk_investigation_note_investigation
        FOREIGN KEY (investigation_id)
        REFERENCES finguard.investigation(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_investigation_note_author
        FOREIGN KEY (author_user_id)
        REFERENCES finguard.user_account(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.investigation_decision_entry (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    investigation_id UUID NOT NULL,
    actor_user_id UUID,
    decision_type TEXT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    details TEXT,
    CONSTRAINT ck_investigation_decision_type_not_blank
        CHECK (btrim(decision_type) <> ''),
    CONSTRAINT fk_investigation_decision_investigation
        FOREIGN KEY (investigation_id)
        REFERENCES finguard.investigation(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_investigation_decision_actor
        FOREIGN KEY (actor_user_id)
        REFERENCES finguard.user_account(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

CREATE TABLE finguard.audit_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_user_id UUID,
    event_type TEXT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    resource_type TEXT,
    resource_identifier TEXT,
    outcome_code TEXT,
    CONSTRAINT ck_audit_event_type_not_blank
        CHECK (btrim(event_type) <> ''),
    CONSTRAINT fk_audit_event_actor
        FOREIGN KEY (actor_user_id)
        REFERENCES finguard.user_account(id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
);

COMMIT;
