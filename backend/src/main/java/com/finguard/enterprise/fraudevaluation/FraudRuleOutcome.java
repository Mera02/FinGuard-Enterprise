
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;

public record FraudRuleOutcome(
        String ruleCode,
        boolean triggered,
        BigDecimal scoreContribution,
        String explanation) {

    public FraudRuleOutcome {

        if (ruleCode == null || ruleCode.isBlank()) {
            throw new IllegalArgumentException(
                "Fraud rule code is required"
            );
        }

        if (scoreContribution == null ||
                scoreContribution.signum() < 0 ||
                scoreContribution.scale() != 4) {
            throw new IllegalArgumentException(
                "Contribution must be nonnegative with scale 4"
            );
        }

        if (triggered != (scoreContribution.signum() > 0)) {
            throw new IllegalArgumentException(
                "Trigger status and contribution are inconsistent"
            );
        }

        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException(
                "Fraud rule explanation is required"
            );
        }
    }
}
