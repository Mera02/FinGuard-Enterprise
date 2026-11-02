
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

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudEvaluationPersistenceService {

    private final JdbcFraudEvaluationRepository repository;
    private final RiskScoringService riskScoringService;

    public FraudEvaluationPersistenceService(
            JdbcFraudEvaluationRepository repository,
            RiskScoringService riskScoringService) {

        this.repository = repository;
        this.riskScoringService = riskScoringService;
    }

    @Transactional
    public UUID saveCompleted(RiskAssessment assessment) {

        if (assessment == null) {
            throw new IllegalArgumentException(
                "Risk assessment is required"
            );
        }

        // Independently verify all inputs before persistence.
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

        // Both the evaluation and its three rule results
        // participate in the same database transaction.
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
