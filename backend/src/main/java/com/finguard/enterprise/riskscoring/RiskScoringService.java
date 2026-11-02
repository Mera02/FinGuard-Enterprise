
package com.finguard.enterprise.riskscoring;

import com.finguard.enterprise.fraudevaluation.FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation.FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.fraudevaluation.HighAmountBamRule;
import com.finguard.enterprise.fraudevaluation.OffHoursUtcRule;
import com.finguard.enterprise.fraudevaluation.SourceVelocity60mRule;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

@Service
public class RiskScoringService {

    private static final BigDecimal ZERO =
        new BigDecimal("0.0000");

    private static final BigDecimal MAX_SCORE =
        new BigDecimal("100.0000");

    private static final BigDecimal LOW_LIMIT =
        new BigDecimal("30.0000");

    private static final BigDecimal HIGH_LIMIT =
        new BigDecimal("60.0000");

    private static final List<String> RULE_ORDER = List.of(
        HighAmountBamRule.RULE_CODE,
        SourceVelocity60mRule.RULE_CODE,
        OffHoursUtcRule.RULE_CODE
    );

    private static final Map<String, BigDecimal> WEIGHTS =
        Map.of(
            HighAmountBamRule.RULE_CODE,
            new BigDecimal("50.0000"),

            SourceVelocity60mRule.RULE_CODE,
            new BigDecimal("30.0000"),

            OffHoursUtcRule.RULE_CODE,
            new BigDecimal("20.0000")
        );

    public record RiskAssessment(
            UUID transactionId,
            BigDecimal riskScore,
            String riskCategoryCode,
            String riskExplanation,
            List<FraudRuleOutcome> ruleOutcomes) {

        public RiskAssessment {
            Objects.requireNonNull(
                transactionId,
                "Transaction ID is required"
            );

            Objects.requireNonNull(
                riskScore,
                "Risk score is required"
            );

            Objects.requireNonNull(
                riskCategoryCode,
                "Risk category is required"
            );

            if (riskExplanation == null ||
                    riskExplanation.isBlank()) {
                throw new IllegalArgumentException(
                    "Risk explanation is required"
                );
            }

            ruleOutcomes = List.copyOf(ruleOutcomes);
        }
    }

    public RiskAssessment assess(RuleSetResult ruleSet) {

        if (ruleSet == null) {
            throw new IllegalArgumentException(
                "Complete rule results are required"
            );
        }

        Map<String, FraudRuleOutcome> byCode =
            new HashMap<>();

        for (FraudRuleOutcome outcome :
                ruleSet.outcomes()) {

            if (outcome == null) {
                throw new IllegalArgumentException(
                    "Null fraud rule outcome"
                );
            }

            BigDecimal approvedWeight =
                WEIGHTS.get(outcome.ruleCode());

            if (approvedWeight == null) {
                throw new IllegalArgumentException(
                    "Unknown fraud rule: " +
                    outcome.ruleCode()
                );
            }

            if (byCode.putIfAbsent(
                    outcome.ruleCode(),
                    outcome) != null) {

                throw new IllegalArgumentException(
                    "Duplicate fraud rule: " +
                    outcome.ruleCode()
                );
            }

            BigDecimal expectedContribution =
                outcome.triggered()
                    ? approvedWeight
                    : ZERO;

            if (outcome.scoreContribution()
                    .compareTo(expectedContribution) != 0) {

                throw new IllegalArgumentException(
                    "Invalid contribution for " +
                    outcome.ruleCode()
                );
            }
        }

        if (byCode.size() != RULE_ORDER.size() ||
                !byCode.keySet().containsAll(RULE_ORDER)) {

            throw new IllegalArgumentException(
                "All three approved rules are required"
            );
        }

        // Always use the approved deterministic order.
        List<FraudRuleOutcome> ordered =
            RULE_ORDER.stream()
                .map(byCode::get)
                .toList();

        BigDecimal score = ZERO;

        for (FraudRuleOutcome outcome : ordered) {
            score = score.add(
                outcome.scoreContribution()
            );
        }

        String category = classify(score);

        String explanation = buildExplanation(
            score,
            category,
            ordered
        );

        return new RiskAssessment(
            ruleSet.transactionId(),
            score,
            category,
            explanation,
            ordered
        );
    }

    public String classify(BigDecimal score) {

        if (score == null ||
                score.signum() < 0 ||
                score.compareTo(MAX_SCORE) > 0 ||
                score.scale() > 4) {

            throw new IllegalArgumentException(
                "Risk score must be between 0 and 100 " +
                "with at most 4 decimal places"
            );
        }

        if (score.compareTo(LOW_LIMIT) < 0) {
            return "LOW";
        }

        if (score.compareTo(HIGH_LIMIT) < 0) {
            return "MEDIUM";
        }

        return "HIGH";
    }

    private String buildExplanation(
            BigDecimal score,
            String category,
            List<FraudRuleOutcome> outcomes) {

        String triggeredDetails = outcomes.stream()
            .filter(FraudRuleOutcome::triggered)
            .map(outcome ->
                outcome.ruleCode() +
                " (+" +
                outcome.scoreContribution().toPlainString() +
                "): " +
                outcome.explanation()
            )
            .collect(Collectors.joining(" "));

        String reason = triggeredDetails.isEmpty()
            ? "No approved fraud rule triggered."
            : "Triggered rules: " + triggeredDetails;

        return "Risk score: " +
            score.toPlainString() +
            " (" + category + "). " +
            reason +
            " This is a deterministic risk indicator, " +
            "not a verified probability of fraud.";
    }
}
