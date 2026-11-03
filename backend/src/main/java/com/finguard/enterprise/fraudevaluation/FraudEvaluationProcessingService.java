
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.alertmanagement.AlertUniquenessService;
import com.finguard.enterprise.alertmanagement
    .AlertUniquenessService.AlertCreationResult;
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.Eligibility;
import com.finguard.enterprise.riskscoring.RiskScoringService;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudEvaluationProcessingService {

    private final JdbcClient jdbcClient;
    private final FraudEvaluationService evaluationService;
    private final FraudRuleSetService ruleSetService;
    private final RiskScoringService scoringService;
    private final FraudEvaluationPersistenceService persistenceService;
    private final AlertUniquenessService alertService;

    public FraudEvaluationProcessingService(
            JdbcClient jdbcClient,
            FraudEvaluationService evaluationService,
            FraudRuleSetService ruleSetService,
            RiskScoringService scoringService,
            FraudEvaluationPersistenceService persistenceService,
            AlertUniquenessService alertService) {

        this.jdbcClient = jdbcClient;
        this.evaluationService = evaluationService;
        this.ruleSetService = ruleSetService;
        this.scoringService = scoringService;
        this.persistenceService = persistenceService;
        this.alertService = alertService;
    }

    public record ProcessingResult(
            UUID transactionId,
            UUID evaluationId,
            UUID alertId) {
    }

    /**
     * Internal processing entry point.
     *
     * Not exposed through any HTTP controller.
     *
     * One PostgreSQL transaction covers:
     * - Candidate locking
     * - Three fraud rule calculations
     * - Risk assessment
     * - Completed evaluation persistence
     * - Three rule-result inserts
     * - Conditional alert creation
     *
     * A failure rolls back every database write.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<ProcessingResult> processPendingTransaction(
            UUID transactionId) {

        if (transactionId == null) {
            throw new IllegalArgumentException(
                "Transaction ID is required"
            );
        }

        // Acquire a pending candidate and lock its row.
        // SKIP LOCKED prevents competing scanners
        // from processing the same transaction.
        //
        // A completed evaluation must never be
        // reevaluated in the approved MVP.
        Optional<EvaluationCandidate> lockedCandidate =
            jdbcClient.sql("""
                SELECT
                    t.id,
                    t.amount,
                    t.currency_code,
                    t.transaction_timestamp,
                    t.source_account_identifier
                FROM finguard.synthetic_transaction t
                WHERE t.id = :transactionId
                  AND t.currency_code = 'BAM'
                  AND t.amount > 0
                  AND t.transaction_timestamp IS NOT NULL
                  AND t.source_account_identifier IS NOT NULL
                  AND BTRIM(t.source_account_identifier) <> ''
                  AND NOT EXISTS (
                      SELECT 1
                      FROM finguard.fraud_evaluation fe
                      WHERE fe.transaction_id = t.id
                  )
                FOR UPDATE OF t SKIP LOCKED
                """)
                .param("transactionId", transactionId)
                .query((rs, rowNum) ->
                    new EvaluationCandidate(
                        rs.getObject("id", UUID.class),
                        rs.getBigDecimal("amount"),
                        rs.getString("currency_code"),
                        rs.getObject(
                            "transaction_timestamp",
                            OffsetDateTime.class
                        ).toInstant(),
                        rs.getString(
                            "source_account_identifier"
                        )
                    )
                )
                .optional();

        // Already evaluated, ineligible or currently
        // locked by another worker.
        if (lockedCandidate.isEmpty()) {
            return Optional.empty();
        }

        EvaluationCandidate candidate =
            lockedCandidate.orElseThrow();

        if (evaluationService.checkEligibility(candidate)
                != Eligibility.ELIGIBLE) {

            throw new IllegalStateException(
                "Locked transaction is not eligible"
            );
        }

        // Rule evaluation uses the approved three rules.
        FraudRuleSetService.RuleSetResult ruleSet =
            ruleSetService.evaluateRules(candidate);

        // Deterministic scoring, category and explanation.
        RiskScoringService.RiskAssessment assessment =
            scoringService.assess(ruleSet);

        // Persist evaluation and all three outcomes.
        // This joins the current transaction.
        UUID evaluationId =
            persistenceService.saveCompleted(assessment);

        // Create an alert only when the approved
        // severity policy qualifies the evaluation.
        //
        // This also joins the SAME transaction.
        Optional<AlertCreationResult> alert =
            alertService.createIfQualified(evaluationId);

        UUID alertId = alert
            .map(AlertCreationResult::alertId)
            .orElse(null);

        // Transaction commits only after this
        // entire method returns successfully.
        return Optional.of(
            new ProcessingResult(
                candidate.transactionId(),
                evaluationId,
                alertId
            )
        );
    }
}
