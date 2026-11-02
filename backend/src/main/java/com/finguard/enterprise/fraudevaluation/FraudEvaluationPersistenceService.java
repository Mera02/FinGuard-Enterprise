
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.fraudevaluation
    .FraudRuleSetService.RuleSetResult;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository.StoredFraudEvaluation;

import com.finguard.enterprise.riskscoring
    .RiskScoringService;

import com.finguard.enterprise.riskscoring
    .RiskScoringService.RiskAssessment;

import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudEvaluationPersistenceService {

    private final JdbcFraudEvaluationRepository repository;
    private final RiskScoringService riskScoringService;
    private final JdbcClient jdbcClient;

    public FraudEvaluationPersistenceService(
            JdbcFraudEvaluationRepository repository,
            RiskScoringService riskScoringService,
            JdbcClient jdbcClient) {

        this.repository = repository;
        this.riskScoringService = riskScoringService;
        this.jdbcClient = jdbcClient;
    }

    public static class AlreadyEvaluatedException
            extends IllegalStateException {

        public AlreadyEvaluatedException(UUID transactionId) {
            super(
                "Transaction already has a completed evaluation: "
                + transactionId
            );
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UUID saveCompleted(RiskAssessment assessment) {

        if (assessment == null) {
            throw new IllegalArgumentException(
                "Risk assessment is required"
            );
        }

        // Validate the complete scoring result before writing.
        RiskAssessment canonical =
            riskScoringService.assess(
                new RuleSetResult(
                    assessment.transactionId(),
                    assessment.ruleOutcomes()
                )
            );

        if (!canonical.equals(assessment)) {
            throw new IllegalArgumentException(
                "Risk assessment does not match approved scoring rules"
            );
        }

        UUID transactionId = canonical.transactionId();

        // Lock the parent transaction row.
        // Concurrent evaluations for this transaction
        // must wait until the current transaction finishes.
        UUID lockedTransaction = jdbcClient.sql("""
            SELECT id
            FROM finguard.synthetic_transaction
            WHERE id = :transactionId
            FOR UPDATE
            """)
            .param("transactionId", transactionId)
            .query(UUID.class)
            .optional()
            .orElseThrow(() ->
                new DataIntegrityViolationException(
                    "Transaction does not exist"
                )
            );

        // Query AFTER obtaining the lock:
        // under READ COMMITTED, this sees the result
        // of a previously committed competing attempt.
        boolean alreadyCompleted = jdbcClient.sql("""
            SELECT EXISTS (
                SELECT 1
                FROM finguard.fraud_evaluation
                WHERE transaction_id = :transactionId
            )
            """)
            .param("transactionId", lockedTransaction)
            .query(Boolean.class)
            .single();

        if (alreadyCompleted) {
            throw new AlreadyEvaluatedException(
                transactionId
            );
        }

        // All four rows are persisted atomically:
        // one evaluation and three rule outcomes.
        // The database UNIQUE constraint provides
        // the final protection against duplicate writes.
        return repository.insert(canonical);
    }

    @Transactional(readOnly = true)
    public Optional<StoredFraudEvaluation> findById(
            UUID evaluationId) {

        if (evaluationId == null) {
            throw new IllegalArgumentException(
                "Evaluation ID is required"
            );
        }

        return repository.findById(evaluationId);
    }
}
