
package com.finguard.enterprise.riskscoring;

import com.finguard.enterprise.fraudevaluation.FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation.FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.fraudevaluation.HighAmountBamRule;
import com.finguard.enterprise.fraudevaluation.OffHoursUtcRule;
import com.finguard.enterprise.fraudevaluation.SourceVelocity60mRule;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RiskScoringServiceTest {

    private final RiskScoringService service =
        new RiskScoringService();

    private static final UUID ID =
        UUID.fromString(
            "92846801-2fb0-4014-82e3-548932470f2f"
        );

    private FraudRuleOutcome outcome(
            String code,
            boolean triggered,
            String weight) {

        return new FraudRuleOutcome(
            code,
            triggered,
            new BigDecimal(
                triggered ? weight : "0.0000"
            ),
            triggered
                ? code + " triggered."
                : code + " did not trigger."
        );
    }

    private RuleSetResult rules(
            boolean highAmount,
            boolean velocity,
            boolean offHours) {

        return new RuleSetResult(
            ID,
            List.of(
                outcome(
                    HighAmountBamRule.RULE_CODE,
                    highAmount,
                    "50.0000"
                ),
                outcome(
                    SourceVelocity60mRule.RULE_CODE,
                    velocity,
                    "30.0000"
                ),
                outcome(
                    OffHoursUtcRule.RULE_CODE,
                    offHours,
                    "20.0000"
                )
            )
        );
    }

    private void assertAssessment(
            boolean highAmount,
            boolean velocity,
            boolean offHours,
            String expectedScore,
            String expectedCategory) {

        var result = service.assess(
            rules(highAmount, velocity, offHours)
        );

        assertEquals(
            new BigDecimal(expectedScore),
            result.riskScore()
        );

        assertEquals(
            expectedCategory,
            result.riskCategoryCode()
        );

        assertEquals(ID, result.transactionId());
        assertEquals(3, result.ruleOutcomes().size());
    }

    @Test
    void noRulesTriggeredProducesZeroLow() {
        assertAssessment(
            false, false, false,
            "0.0000", "LOW"
        );
    }

    @Test
    void onlyHighAmountProducesFiftyMedium() {
        assertAssessment(
            true, false, false,
            "50.0000", "MEDIUM"
        );
    }

    @Test
    void onlyVelocityProducesThirtyMedium() {
        assertAssessment(
            false, true, false,
            "30.0000", "MEDIUM"
        );
    }

    @Test
    void onlyOffHoursProducesTwentyLow() {
        assertAssessment(
            false, false, true,
            "20.0000", "LOW"
        );
    }

    @Test
    void highAmountAndVelocityProduceEightyHigh() {
        assertAssessment(
            true, true, false,
            "80.0000", "HIGH"
        );
    }

    @Test
    void highAmountAndOffHoursProduceSeventyHigh() {
        assertAssessment(
            true, false, true,
            "70.0000", "HIGH"
        );
    }

    @Test
    void velocityAndOffHoursProduceFiftyMedium() {
        assertAssessment(
            false, true, true,
            "50.0000", "MEDIUM"
        );
    }

    @Test
    void allRulesProduceOneHundredHigh() {
        assertAssessment(
            true, true, true,
            "100.0000", "HIGH"
        );
    }

    @Test
    void identicalInputsProduceIdenticalAssessment() {
        var input = rules(true, false, true);

        assertEquals(
            service.assess(input),
            service.assess(input)
        );
    }

    @Test
    void inputRuleOrderDoesNotChangeResult() {
        var input = rules(true, true, false);

        var reversed = new RuleSetResult(
            ID,
            input.outcomes()
                .reversed()
        );

        assertEquals(
            service.assess(input),
            service.assess(reversed)
        );
    }

    @Test
    void explanationIncludesTriggeredContributors() {
        var result = service.assess(
            rules(true, false, true)
        );

        assertTrue(
            result.riskExplanation()
                .contains("HIGH_AMOUNT_BAM")
        );

        assertTrue(
            result.riskExplanation()
                .contains("OFF_HOURS_UTC")
        );

        assertTrue(
            result.riskExplanation()
                .contains("70.0000")
        );

        assertTrue(
            result.riskExplanation()
                .contains("HIGH")
        );

        assertTrue(
            result.riskExplanation()
                .contains("not a verified probability")
        );
    }

    @Test
    void noTriggerExplanationIsTruthful() {
        var result = service.assess(
            rules(false, false, false)
        );

        assertTrue(
            result.riskExplanation()
                .contains("No approved fraud rule triggered")
        );

        assertEquals(
            "LOW",
            result.riskCategoryCode()
        );
    }

    @Test
    void resultOutcomesAreImmutable() {
        var result = service.assess(
            rules(true, true, true)
        );

        assertThrows(
            UnsupportedOperationException.class,
            () -> result.ruleOutcomes().clear()
        );
    }

    @Test
    void nullRuleSetIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.assess(null)
        );
    }

    @Test
    void duplicateRuleIsRejected() {
        var high = outcome(
            HighAmountBamRule.RULE_CODE,
            true,
            "50.0000"
        );

        var input = new RuleSetResult(
            ID,
            List.of(
                high,
                high,
                outcome(
                    OffHoursUtcRule.RULE_CODE,
                    false,
                    "20.0000"
                )
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.assess(input)
        );
    }

    @Test
    void unknownRuleIsRejected() {
        var input = new RuleSetResult(
            ID,
            List.of(
                outcome(
                    HighAmountBamRule.RULE_CODE,
                    true,
                    "50.0000"
                ),
                outcome(
                    SourceVelocity60mRule.RULE_CODE,
                    false,
                    "30.0000"
                ),
                outcome(
                    "UNKNOWN_RULE",
                    false,
                    "0.0000"
                )
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.assess(input)
        );
    }

    @Test
    void incorrectTriggeredContributionIsRejected() {
        var input = new RuleSetResult(
            ID,
            List.of(
                outcome(
                    HighAmountBamRule.RULE_CODE,
                    true,
                    "30.0000"
                ),
                outcome(
                    SourceVelocity60mRule.RULE_CODE,
                    false,
                    "30.0000"
                ),
                outcome(
                    OffHoursUtcRule.RULE_CODE,
                    false,
                    "20.0000"
                )
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.assess(input)
        );
    }

    
    @Test
    void incorrectUntriggeredContributionIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> {
                new FraudRuleOutcome(
                    HighAmountBamRule.RULE_CODE,
                    false,
                    new BigDecimal("10.0000"),
                    "Invalid contribution"
                );
            }
        );
    }


    @Test
    void incompleteRuleSetIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new RuleSetResult(
                ID,
                List.of(
                    outcome(
                        HighAmountBamRule.RULE_CODE,
                        true,
                        "50.0000"
                    ),
                    outcome(
                        OffHoursUtcRule.RULE_CODE,
                        false,
                        "20.0000"
                    )
                )
            )
        );
    }

    @Test
    void lowClassificationBoundariesAreCorrect() {
        assertEquals(
            "LOW",
            service.classify(
                new BigDecimal("0.0000")
            )
        );

        assertEquals(
            "LOW",
            service.classify(
                new BigDecimal("29.9999")
            )
        );
    }

    @Test
    void mediumClassificationBoundariesAreCorrect() {
        assertEquals(
            "MEDIUM",
            service.classify(
                new BigDecimal("30.0000")
            )
        );

        assertEquals(
            "MEDIUM",
            service.classify(
                new BigDecimal("59.9999")
            )
        );
    }

    @Test
    void highClassificationBoundariesAreCorrect() {
        assertEquals(
            "HIGH",
            service.classify(
                new BigDecimal("60.0000")
            )
        );

        assertEquals(
            "HIGH",
            service.classify(
                new BigDecimal("100.0000")
            )
        );
    }

    @Test
    void negativeRiskScoreIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.classify(
                new BigDecimal("-0.0001")
            )
        );
    }

    @Test
    void scoreAboveOneHundredIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.classify(
                new BigDecimal("100.0001")
            )
        );
    }

    @Test
    void nullScoreIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.classify(null)
        );
    }

    @Test
    void excessivePrecisionIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.classify(
                new BigDecimal("59.99999")
            )
        );
    }
}
