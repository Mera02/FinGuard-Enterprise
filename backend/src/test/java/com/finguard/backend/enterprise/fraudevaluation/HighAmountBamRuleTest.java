
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

import static org.junit.jupiter.api.Assertions.*;

class HighAmountBamRuleTest {

    private final HighAmountBamRule rule =
        new HighAmountBamRule();

    private static final UUID ID =
        UUID.fromString(
            "92846801-2fb0-4014-82e3-548932470f2f"
        );

    private static final Instant TIME =
        Instant.parse("2026-11-02T10:00:00Z");

    private EvaluationCandidate candidate(
            UUID id,
            BigDecimal amount,
            String currency,
            Instant timestamp,
            String source) {

        return new EvaluationCandidate(
            id,
            amount,
            currency,
            timestamp,
            source
        );
    }

    private EvaluationCandidate valid(String amount) {
        return candidate(
            ID,
            new BigDecimal(amount),
            "BAM",
            TIME,
            "SYNTH-ACC-001"
        );
    }

    private void assertRejected(
            EvaluationCandidate candidate) {

        assertThrows(
            IllegalArgumentException.class,
            () -> rule.evaluate(candidate)
        );
    }

    @Test
    void belowThresholdDoesNotTrigger() {
        var result =
            rule.evaluate(valid("9999.9999"));

        assertFalse(result.triggered());
        assertEquals(
            new BigDecimal("0.0000"),
            result.scoreContribution()
        );

        assertTrue(
            result.explanation().contains("below")
        );
    }

    @Test
    void exactlyAtThresholdTriggers() {
        var result =
            rule.evaluate(valid("10000.0000"));

        assertTrue(result.triggered());
        assertEquals(
            "HIGH_AMOUNT_BAM",
            result.ruleCode()
        );
        assertEquals(
            new BigDecimal("50.0000"),
            result.scoreContribution()
        );

        assertTrue(
            result.explanation().contains("10000.0000")
        );
    }

    @Test
    void aboveThresholdTriggers() {
        var result =
            rule.evaluate(valid("10000.0001"));

        assertTrue(result.triggered());
        assertEquals(
            new BigDecimal("50.0000"),
            result.scoreContribution()
        );
    }

    @Test
    void largeAmountStillContributesOnlyFifty() {
        var result =
            rule.evaluate(valid("500000.0000"));

        assertTrue(result.triggered());
        assertEquals(
            new BigDecimal("50.0000"),
            result.scoreContribution()
        );
    }

    @Test
    void identicalInputsProduceIdenticalResults() {
        var input = valid("15000.0000");

        var first = rule.evaluate(input);
        var second = rule.evaluate(input);

        assertEquals(first, second);
    }

    @Test
    void euroTransactionIsRejected() {
        assertRejected(candidate(
            ID,
            new BigDecimal("20000.0000"),
            "EUR",
            TIME,
            "SYNTH-ACC-001"
        ));
    }

    @Test
    void zeroAmountIsRejected() {
        assertRejected(valid("0.0000"));
    }

    @Test
    void negativeAmountIsRejected() {
        assertRejected(valid("-10000.0000"));
    }

    @Test
    void missingAmountIsRejected() {
        assertRejected(candidate(
            ID,
            null,
            "BAM",
            TIME,
            "SYNTH-ACC-001"
        ));
    }

    @Test
    void missingTimestampIsRejected() {
        assertRejected(candidate(
            ID,
            new BigDecimal("10000.0000"),
            "BAM",
            null,
            "SYNTH-ACC-001"
        ));
    }

    @Test
    void blankSourceIsRejected() {
        assertRejected(candidate(
            ID,
            new BigDecimal("10000.0000"),
            "BAM",
            TIME,
            "  "
        ));
    }

    @Test
    void missingTransactionIdIsRejected() {
        assertRejected(candidate(
            null,
            new BigDecimal("10000.0000"),
            "BAM",
            TIME,
            "SYNTH-ACC-001"
        ));
    }

    @Test
    void nullCandidateIsRejected() {
        assertRejected(null);
    }

    @Test
    void unsupportedAmountPrecisionIsRejected() {
        assertRejected(valid("10000.00001"));
    }
}
