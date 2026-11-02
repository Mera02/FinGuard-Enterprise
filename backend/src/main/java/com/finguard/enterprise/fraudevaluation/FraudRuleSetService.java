
package com.finguard.enterprise.fraudevaluation;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.Eligibility;

@Service
public class FraudRuleSetService {

    private final FraudEvaluationService evaluationService;
    private final HighAmountBamRule highAmountRule;
    private final JdbcSourceVelocityCounter velocityCounter;
    private final SourceVelocity60mRule velocityRule;
    private final OffHoursUtcRule offHoursRule;

    public FraudRuleSetService(
            FraudEvaluationService evaluationService,
            HighAmountBamRule highAmountRule,
            JdbcSourceVelocityCounter velocityCounter,
            SourceVelocity60mRule velocityRule,
            OffHoursUtcRule offHoursRule) {

        this.evaluationService = evaluationService;
        this.highAmountRule = highAmountRule;
        this.velocityCounter = velocityCounter;
        this.velocityRule = velocityRule;
        this.offHoursRule = offHoursRule;
    }

    public record RuleSetResult(
            UUID transactionId,
            List<FraudRuleOutcome> outcomes) {

        public RuleSetResult {
            Objects.requireNonNull(transactionId);
            outcomes = List.copyOf(outcomes);

            if (outcomes.size() != 3) {
                throw new IllegalArgumentException(
                    "Exactly three rule outcomes are required"
                );
            }
        }

        public List<String> triggeredRuleCodes() {
            return outcomes.stream()
                .filter(FraudRuleOutcome::triggered)
                .map(FraudRuleOutcome::ruleCode)
                .toList();
        }
    }

    @Transactional(readOnly = true)
    public RuleSetResult evaluateRules(
            EvaluationCandidate candidate) {

        if (evaluationService.checkEligibility(candidate)
                != Eligibility.ELIGIBLE) {

            throw new IllegalArgumentException(
                "Transaction is not eligible for fraud evaluation"
            );
        }

        long velocityCount =
            velocityCounter.count(candidate);

        List<FraudRuleOutcome> outcomes = List.of(
            highAmountRule.evaluate(candidate),
            velocityRule.evaluate(candidate, velocityCount),
            offHoursRule.evaluate(candidate)
        );

        return new RuleSetResult(
            candidate.transactionId(),
            outcomes
        );
    }
}
