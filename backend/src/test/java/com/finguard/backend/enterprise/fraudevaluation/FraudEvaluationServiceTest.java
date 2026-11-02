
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
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.Eligibility;

class FraudEvaluationServiceTest {

    private JdbcFraudEvaluationCandidateReader reader;
    private FraudEvaluationService service;

    private final Instant timestamp =
        Instant.parse("2026-11-02T10:00:00Z");

    @BeforeEach
    void setUp() {
        reader = mock(
            JdbcFraudEvaluationCandidateReader.class
        );

        service = new FraudEvaluationService(reader);
    }

    private EvaluationCandidate candidate(
            BigDecimal amount,
            String currency,
            Instant time,
            String source) {

        return new EvaluationCandidate(
            UUID.fromString(
                "92846801-2fb0-4014-82e3-548932470f2f"
            ),
            amount,
            currency,
            time,
            source
        );
    }

    private EvaluationCandidate validCandidate() {
        return candidate(
            new BigDecimal("1250.50"),
            "BAM",
            timestamp,
            "SYNTH-ACC-001"
        );
    }

    @Test
    void validBamTransactionIsEligible() {
        assertEquals(
            Eligibility.ELIGIBLE,
            service.checkEligibility(validCandidate())
        );
    }

    @Test
    void euroTransactionIsIneligible() {
        assertEquals(
            Eligibility.UNSUPPORTED_CURRENCY,
            service.checkEligibility(
                candidate(
                    new BigDecimal("100"),
                    "EUR",
                    timestamp,
                    "SYNTH-ACC-001"
                )
            )
        );
    }

    @Test
    void zeroAmountIsIneligible() {
        assertEquals(
            Eligibility.NON_POSITIVE_AMOUNT,
            service.checkEligibility(
                candidate(
                    BigDecimal.ZERO,
                    "BAM",
                    timestamp,
                    "SYNTH-ACC-001"
                )
            )
        );
    }

    @Test
    void negativeAmountIsIneligible() {
        assertEquals(
            Eligibility.NON_POSITIVE_AMOUNT,
            service.checkEligibility(
                candidate(
                    new BigDecimal("-100"),
                    "BAM",
                    timestamp,
                    "SYNTH-ACC-001"
                )
            )
        );
    }

    @Test
    void missingAmountIsIneligible() {
        assertEquals(
            Eligibility.MISSING_AMOUNT,
            service.checkEligibility(
                candidate(
                    null,
                    "BAM",
                    timestamp,
                    "SYNTH-ACC-001"
                )
            )
        );
    }

    @Test
    void missingTimestampIsIneligible() {
        assertEquals(
            Eligibility.MISSING_TIMESTAMP,
            service.checkEligibility(
                candidate(
                    new BigDecimal("100"),
                    "BAM",
                    null,
                    "SYNTH-ACC-001"
                )
            )
        );
    }

    @Test
    void missingSourceIsIneligible() {
        assertEquals(
            Eligibility.MISSING_SOURCE,
            service.checkEligibility(
                candidate(
                    new BigDecimal("100"),
                    "BAM",
                    timestamp,
                    "   "
                )
            )
        );
    }

    @Test
    void missingTransactionIdIsIneligible() {
        var input = new EvaluationCandidate(
            null,
            new BigDecimal("100"),
            "BAM",
            timestamp,
            "SYNTH-ACC-001"
        );

        assertEquals(
            Eligibility.MISSING_TRANSACTION_ID,
            service.checkEligibility(input)
        );
    }

    @Test
    void nullCandidateIsIneligible() {
        assertEquals(
            Eligibility.MISSING_TRANSACTION_ID,
            service.checkEligibility(null)
        );
    }

    @Test
    void eligibleCandidateIsHandedToProcessor() {
        var input = validCandidate();

        when(reader.findPendingCandidates(10))
            .thenReturn(List.of(input));

        var processor =
            mock(FraudEvaluationService.EvaluationProcessor.class);

        var result =
            service.coordinateBatch(10, processor);

        assertEquals(1, result.candidatesLoaded());
        assertEquals(1, result.handedOff());
        assertEquals(0, result.skipped());

        verify(processor).process(input);
    }

    @Test
    void ineligibleCandidateIsNeverProcessed() {
        var input = candidate(
            new BigDecimal("100"),
            "USD",
            timestamp,
            "SYNTH-ACC-001"
        );

        when(reader.findPendingCandidates(10))
            .thenReturn(List.of(input));

        var processor =
            mock(FraudEvaluationService.EvaluationProcessor.class);

        var result =
            service.coordinateBatch(10, processor);

        assertEquals(0, result.handedOff());
        assertEquals(1, result.skipped());

        verifyNoInteractions(processor);
    }

    @Test
    void processingFailureIsNotReportedAsSuccess() {
        var input = validCandidate();

        when(reader.findPendingCandidates(10))
            .thenReturn(List.of(input));

        var processor =
            mock(FraudEvaluationService.EvaluationProcessor.class);

        doThrow(new IllegalStateException("Rule failed"))
            .when(processor)
            .process(input);

        assertThrows(
            IllegalStateException.class,
            () -> service.coordinateBatch(10, processor)
        );
    }

    @Test
    void emptyCandidateBatchIsSupported() {
        when(reader.findPendingCandidates(10))
            .thenReturn(List.of());

        var processor =
            mock(FraudEvaluationService.EvaluationProcessor.class);

        var result =
            service.coordinateBatch(10, processor);

        assertEquals(0, result.candidatesLoaded());
        assertEquals(0, result.handedOff());
        assertEquals(0, result.skipped());

        verifyNoInteractions(processor);
    }
}
