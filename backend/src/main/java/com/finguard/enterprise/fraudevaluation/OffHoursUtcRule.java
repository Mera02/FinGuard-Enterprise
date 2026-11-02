
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;
import java.time.ZoneOffset;

import org.springframework.stereotype.Component;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

@Component
public class OffHoursUtcRule {

    public static final String RULE_CODE =
        "OFF_HOURS_UTC";

    private static final BigDecimal CONTRIBUTION =
        new BigDecimal("20.0000");

    private static final BigDecimal ZERO =
        new BigDecimal("0.0000");

    public FraudRuleOutcome evaluate(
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
                "An eligible BAM transaction is required"
            );
        }

        int utcHour = candidate.transactionTimestamp()
            .atZone(ZoneOffset.UTC)
            .getHour();

        boolean triggered = utcHour < 6;

        BigDecimal contribution =
            triggered ? CONTRIBUTION : ZERO;

        String explanation =
            triggered
                ? "Transaction occurred during the approved "
                    + "UTC off-hours interval [00:00, 06:00)."
                : "Transaction occurred outside the approved "
                    + "UTC off-hours interval [00:00, 06:00).";

        return new FraudRuleOutcome(
            RULE_CODE,
            triggered,
            contribution,
            explanation
        );
    }
}
