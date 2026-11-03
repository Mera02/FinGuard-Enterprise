
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.fraudevaluation
    .FraudRuleSetService.RuleSetResult;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository.StoredFraudEvaluation;

import com.finguard.enterprise.riskscoring
    .RiskScoringService;

import com.finguard.enterprise.riskscoring
    .RiskScoringService.RiskAssessment;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertDecisionService {

    private final JdbcFraudEvaluationRepository repository;
    private final RiskScoringService scoringService;
    private final AlertSeverityPolicy severityPolicy;

    public AlertDecisionService(
            JdbcFraudEvaluationRepository repository,
            RiskScoringService scoringService,
            AlertSeverityPolicy severityPolicy) {

        this.repository = repository;
        this.scoringService = scoringService;
        this.severityPolicy = severityPolicy;
    }

    public record AlertDecision(
            UUID evaluationId,
            String severityCode,
            String initialStatusCode) {
    }

    @Transactional(readOnly = true)
    public Optional<AlertDecision> decide(
            UUID evaluationId) {

        if (evaluationId == null) {
            throw new IllegalArgumentException(
                "Evaluation ID is required"
            );
        }

        // Only consider evaluations that actually exist
        // in PostgreSQL.
        StoredFraudEvaluation stored = repository
            .findById(evaluationId)
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Completed fraud evaluation not found"
                )
            );

        if (!evaluationId.equals(stored.evaluationId()) ||
                stored.evaluatedAt() == null) {

            throw new IllegalStateException(
                "Stored fraud evaluation is incomplete"
            );
        }

        RiskAssessment verified;

        try {
            verified = scoringService.assess(
                new RuleSetResult(
                    stored.transactionId(),
                    stored.ruleOutcomes()
                )
            );
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(
                "Stored fraud evaluation has invalid rule results",
                ex
            );
        }

        // Reject mismatched scores, categories,
        // explanations, or rule outcomes.
        if (verified.riskScore()
                    .compareTo(stored.riskScore()) != 0 ||
                !verified.riskCategoryCode()
                    .equals(stored.riskCategoryCode()) ||
                !verified.riskExplanation()
                    .equals(stored.riskExplanation()) ||
                !verified.ruleOutcomes()
                    .equals(stored.ruleOutcomes())) {

            throw new IllegalStateException(
                "Stored fraud evaluation does not match " +
                "approved scoring rules"
            );
        }

        return severityPolicy.classify(
            verified.riskScore()
        ).map(severity ->
            new AlertDecision(
                evaluationId,
                severity,
                "NEW"
            )
        );
    }
}
