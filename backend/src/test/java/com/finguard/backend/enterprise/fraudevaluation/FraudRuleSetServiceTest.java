
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

class FraudRuleSetServiceTest {

    private JdbcSourceVelocityCounter counter;
    private FraudRuleSetService service;

    @BeforeEach
    void setUp() {
        counter = mock(JdbcSourceVelocityCounter.class);

        service = new FraudRuleSetService(
            new FraudEvaluationService(
                mock(JdbcFraudEvaluationCandidateReader.class)
            ),
            new HighAmountBamRule(),
            counter,
            new SourceVelocity60mRule(),
            new OffHoursUtcRule()
        );
    }

    private EvaluationCandidate candidate(
            String amount,
            String timestamp) {

        return new EvaluationCandidate(
            UUID.fromString(
                "92846801-2fb0-4014-82e3-548932470f2f"
            ),
            new BigDecimal(amount),
            "BAM",
            Instant.parse(timestamp),
            "SYNTH-ACC-001"
        );
    }

    private FraudRuleSetService.RuleSetResult evaluate(
            EvaluationCandidate candidate,
            long velocityCount) {

        when(counter.count(candidate))
            .thenReturn(velocityCount);

        return service.evaluateRules(candidate);
    }

    @Test
    void threeOrMoreTransactionsTriggerVelocity() {
        var input = candidate(
            "100.0000",
            "2026-11-02T12:00:00Z"
        );

        var result = evaluate(input, 3);

        assertTrue(result.outcomes().get(1).triggered());
        assertEquals(
            new BigDecimal("30.0000"),
            result.outcomes().get(1).scoreContribution()
        );
    }

    @Test
    void twoTransactionsDoNotTriggerVelocity() {
        var input = candidate(
            "100.0000",
            "2026-11-02T12:00:00Z"
        );

        var result = evaluate(input, 2);

        assertFalse(result.outcomes().get(1).triggered());
        assertEquals(
            new BigDecimal("0.0000"),
            result.outcomes().get(1).scoreContribution()
        );
    }

    @Test
    void midnightUtcTriggersOffHours() {
        var input = candidate(
            "100.0000",
            "2026-11-02T00:00:00Z"
        );

        var result = evaluate(input, 1);

        assertTrue(result.outcomes().get(2).triggered());
    }

    @Test
    void justBeforeSixUtcTriggersOffHours() {
        var input = candidate(
            "100.0000",
            "2026-11-02T05:59:59Z"
        );

        var result = evaluate(input, 1);

        assertTrue(result.outcomes().get(2).triggered());
    }

    @Test
    void exactlySixUtcDoesNotTrigger() {
        var input = candidate(
            "100.0000",
            "2026-11-02T06:00:00Z"
        );

        var result = evaluate(input, 1);

        assertFalse(result.outcomes().get(2).triggered());
    }

    @Test
    void twentyThreeUtcDoesNotTrigger() {
        var input = candidate(
            "100.0000",
            "2026-11-02T23:00:00Z"
        );

        var result = evaluate(input, 1);

        assertFalse(result.outcomes().get(2).triggered());
    }

    @Test
    void allThreeRulesCanTrigger() {
        var input = candidate(
            "10000.0000",
            "2026-11-02T02:00:00Z"
        );

        var result = evaluate(input, 3);

        assertEquals(
            List.of(
                "HIGH_AMOUNT_BAM",
                "SOURCE_VELOCITY_60M",
                "OFF_HOURS_UTC"
            ),
            result.triggeredRuleCodes()
        );

        assertEquals(3, result.outcomes().size());

        assertEquals(
            List.of(
                new BigDecimal("50.0000"),
                new BigDecimal("30.0000"),
                new BigDecimal("20.0000")
            ),
            result.outcomes().stream()
                .map(FraudRuleOutcome::scoreContribution)
                .toList()
        );
    }

    @Test
    void noRulesCanTrigger() {
        var input = candidate(
            "500.0000",
            "2026-11-02T12:00:00Z"
        );

        var result = evaluate(input, 1);

        assertTrue(result.triggeredRuleCodes().isEmpty());

        assertTrue(result.outcomes().stream()
            .noneMatch(FraudRuleOutcome::triggered));
    }

    @Test
    void identicalInputsProduceIdenticalResults() {
        var input = candidate(
            "12000.0000",
            "2026-11-02T03:00:00Z"
        );

        var first = evaluate(input, 3);
        var second = evaluate(input, 3);

        assertEquals(first, second);
    }

    @Test
    void invalidCandidateIsRejectedBeforeDatabaseAccess() {
        var invalid = new EvaluationCandidate(
            UUID.randomUUID(),
            BigDecimal.ZERO,
            "BAM",
            Instant.parse("2026-11-02T12:00:00Z"),
            "SYNTH-ACC-001"
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.evaluateRules(invalid)
        );

        verifyNoInteractions(counter);
    }

    @Test
    void databaseFailureIsNotConvertedToZeroRisk() {
        var input = candidate(
            "100.0000",
            "2026-11-02T12:00:00Z"
        );

        when(counter.count(input))
            .thenThrow(new IllegalStateException("DB failure"));

        assertThrows(
            IllegalStateException.class,
            () -> service.evaluateRules(input)
        );
    }

    @Test
    void missingStoredTransactionIsRejected() {
        var input = candidate(
            "100.0000",
            "2026-11-02T12:00:00Z"
        );

        when(counter.count(input)).thenReturn(0L);

        assertThrows(
            IllegalStateException.class,
            () -> service.evaluateRules(input)
        );
    }

    @Test
    void ruleOutcomesCannotBeModified() {
        var input = candidate(
            "10000.0000",
            "2026-11-02T02:00:00Z"
        );

        var result = evaluate(input, 3);

        assertThrows(
            UnsupportedOperationException.class,
            () -> result.outcomes().clear()
        );
    }
}
