
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

@Component
public class HighAmountBamRule {

    public static final String RULE_CODE =
        "HIGH_AMOUNT_BAM";

    public static final BigDecimal THRESHOLD =
        new BigDecimal("10000.0000");

    public static final BigDecimal CONTRIBUTION =
        new BigDecimal("50.0000");

    private static final BigDecimal ZERO =
        new BigDecimal("0.0000");

    public FraudRuleOutcome evaluate(
            EvaluationCandidate candidate) {

        validateEligibility(candidate);

        BigDecimal amount;

        try {
            amount = candidate.amount().setScale(
                4,
                RoundingMode.UNNECESSARY
            );
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                "Amount exceeds supported precision",
                ex
            );
        }

        boolean triggered =
            amount.compareTo(THRESHOLD) >= 0;

        BigDecimal contribution =
            triggered ? CONTRIBUTION : ZERO;

        String explanation;

        if (triggered) {
            explanation =
                "Transaction amount " +
                amount.toPlainString() +
                " BAM meets or exceeds the " +
                "high-amount threshold of " +
                THRESHOLD.toPlainString() +
                " BAM.";
        } else {
            explanation =
                "Transaction amount " +
                amount.toPlainString() +
                " BAM is below the " +
                "high-amount threshold of " +
                THRESHOLD.toPlainString() +
                " BAM.";
        }

        return new FraudRuleOutcome(
            RULE_CODE,
            triggered,
            contribution,
            explanation
        );
    }

    private void validateEligibility(
            EvaluationCandidate candidate) {

        if (candidate == null ||
                candidate.transactionId() == null ||
                candidate.amount() == null ||
                candidate.amount().signum() <= 0 ||
                !"BAM".equals(candidate.currencyCode()) ||
                candidate.transactionTimestamp() == null ||
                candidate.sourceAccountIdentifier() == null ||
                candidate.sourceAccountIdentifier().isBlank()) {

            throw new IllegalArgumentException(
                "A complete eligible BAM transaction is required"
            );
        }
    }
}
