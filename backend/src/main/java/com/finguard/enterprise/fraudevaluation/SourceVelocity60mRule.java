
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

@Component
public class SourceVelocity60mRule {

    public static final String RULE_CODE =
        "SOURCE_VELOCITY_60M";

    private static final long THRESHOLD = 3;

    private static final BigDecimal CONTRIBUTION =
        new BigDecimal("30.0000");

    private static final BigDecimal ZERO =
        new BigDecimal("0.0000");

    public FraudRuleOutcome evaluate(
            EvaluationCandidate candidate,
            long distinctTransactionCount) {

        if (candidate == null ||
                candidate.transactionId() == null ||
                candidate.amount() == null ||
                candidate.amount().signum() <= 0 ||
                !"BAM".equals(candidate.currencyCode()) ||
                candidate.transactionTimestamp() == null ||
                candidate.sourceAccountIdentifier() == null ||
                candidate.sourceAccountIdentifier().isBlank()) {

            throw new IllegalArgumentException(
                "An eligible BAM transaction is required"
            );
        }

        if (distinctTransactionCount < 1) {
            throw new IllegalStateException(
                "Source velocity snapshot does not contain the evaluated transaction"
            );
        }

        boolean triggered =
            distinctTransactionCount >= THRESHOLD;

        BigDecimal contribution =
            triggered ? CONTRIBUTION : ZERO;

        String explanation =
            "Source account " +
            candidate.sourceAccountIdentifier() +
            " has " +
            distinctTransactionCount +
            " distinct stored BAM transactions " +
            "within the preceding 60-minute window. " +
            (triggered
                ? "Velocity threshold of 3 was met."
                : "Velocity threshold of 3 was not met.");

        return new FraudRuleOutcome(
            RULE_CODE,
            triggered,
            contribution,
            explanation
        );
    }
}
