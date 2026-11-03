
package com.finguard.enterprise.alertmanagement;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.stereotype.Component;

@Component
public class AlertSeverityPolicy {

    private static final BigDecimal MINIMUM_ALERT_SCORE =
        new BigDecimal("50.0000");

    private static final BigDecimal CRITICAL_THRESHOLD =
        new BigDecimal("80.0000");

    private static final BigDecimal MAXIMUM_SCORE =
        new BigDecimal("100.0000");

    public Optional<String> classify(BigDecimal score) {

        if (score == null ||
                score.signum() < 0 ||
                score.compareTo(MAXIMUM_SCORE) > 0 ||
                score.scale() > 4) {

            throw new IllegalArgumentException(
                "Risk score must be between 0 and 100 " +
                "with at most 4 decimal places"
            );
        }

        if (score.compareTo(MINIMUM_ALERT_SCORE) < 0) {
            return Optional.empty();
        }

        if (score.compareTo(CRITICAL_THRESHOLD) < 0) {
            return Optional.of("ELEVATED");
        }

        return Optional.of("CRITICAL");
    }
}
