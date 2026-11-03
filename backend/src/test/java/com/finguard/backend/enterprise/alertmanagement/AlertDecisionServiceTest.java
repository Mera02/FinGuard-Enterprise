
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.fraudevaluation
    .FraudRuleOutcome;

import com.finguard.enterprise.fraudevaluation
    .FraudRuleSetService.RuleSetResult;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository.StoredFraudEvaluation;

import com.finguard.enterprise.riskscoring
    .RiskScoringService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AlertDecisionServiceTest {

    private static final UUID EVALUATION_ID =
        UUID.fromString(
            "e72d39de-60ad-4bd9-9a0c-e4cf39031f26"
        );

    private static final UUID TRANSACTION_ID =
        UUID.fromString(
            "b2e96633-d37f-4bb3-9ef3-9afe8b508567"
        );

    private JdbcFraudEvaluationRepository repository;
    private RiskScoringService scoringService;
    private AlertSeverityPolicy severityPolicy;
    private AlertDecisionService service;

    @BeforeEach
    void setUp() {
        repository = mock(
            JdbcFraudEvaluationRepository.class
        );

        scoringService = new RiskScoringService();
        severityPolicy = new AlertSeverityPolicy();

        service = new AlertDecisionService(
            repository,
            scoringService,
            severityPolicy
        );
    }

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

    private StoredFraudEvaluation stored(
            boolean highAmount,
            boolean velocity,
            boolean offHours) {

        var assessment = scoringService.assess(
            new RuleSetResult(
                TRANSACTION_ID,
                List.of(
                    outcome(
                        "HIGH_AMOUNT_BAM",
                        highAmount,
                        "50.0000"
                    ),
                    outcome(
                        "SOURCE_VELOCITY_60M",
                        velocity,
                        "30.0000"
                    ),
                    outcome(
                        "OFF_HOURS_UTC",
                        offHours,
                        "20.0000"
                    )
                )
            )
        );

        return new StoredFraudEvaluation(
            EVALUATION_ID,
            TRANSACTION_ID,
            Instant.parse("2026-11-03T08:00:00Z"),
            assessment.riskScore(),
            assessment.riskCategoryCode(),
            assessment.riskExplanation(),
            assessment.ruleOutcomes()
        );
    }

    private Optional<AlertDecisionService.AlertDecision>
            decideFor(StoredFraudEvaluation evaluation) {

        when(repository.findById(EVALUATION_ID))
            .thenReturn(Optional.of(evaluation));

        return service.decide(EVALUATION_ID);
    }

    @Test
    void scoreBelowFiftyDoesNotQualify() {
        assertTrue(
            severityPolicy.classify(
                new BigDecimal("49.9999")
            ).isEmpty()
        );
    }

    @Test
    void zeroScoreDoesNotQualify() {
        assertTrue(
            severityPolicy.classify(
                BigDecimal.ZERO
            ).isEmpty()
        );
    }

    @Test
    void exactlyFiftyIsElevated() {
        assertEquals(
            "ELEVATED",
            severityPolicy.classify(
                new BigDecimal("50.0000")
            ).orElseThrow()
        );
    }

    @Test
    void justBelowEightyIsElevated() {
        assertEquals(
            "ELEVATED",
            severityPolicy.classify(
                new BigDecimal("79.9999")
            ).orElseThrow()
        );
    }

    @Test
    void exactlyEightyIsCritical() {
        assertEquals(
            "CRITICAL",
            severityPolicy.classify(
                new BigDecimal("80.0000")
            ).orElseThrow()
        );
    }

    @Test
    void oneHundredIsCritical() {
        assertEquals(
            "CRITICAL",
            severityPolicy.classify(
                new BigDecimal("100.0000")
            ).orElseThrow()
        );
    }

    @Test
    void invalidScoresAreRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> severityPolicy.classify(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> severityPolicy.classify(
                new BigDecimal("-0.0001")
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> severityPolicy.classify(
                new BigDecimal("100.0001")
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> severityPolicy.classify(
                new BigDecimal("50.00001")
            )
        );
    }

    @Test
    void completedScoreFiftyProducesElevatedDecision() {
        var decision = decideFor(
            stored(true, false, false)
        ).orElseThrow();

        assertEquals(
            EVALUATION_ID,
            decision.evaluationId()
        );

        assertEquals(
            "ELEVATED",
            decision.severityCode()
        );

        assertEquals(
            "NEW",
            decision.initialStatusCode()
        );
    }

    @Test
    void completedScoreEightyProducesCriticalDecision() {
        var decision = decideFor(
            stored(true, true, false)
        ).orElseThrow();

        assertEquals(
            "CRITICAL",
            decision.severityCode()
        );
    }

    @Test
    void completedScoreSeventyIsElevatedNotCritical() {
        var decision = decideFor(
            stored(true, false, true)
        ).orElseThrow();

        assertEquals(
            "ELEVATED",
            decision.severityCode()
        );
    }

    @Test
    void completedZeroScoreProducesNoAlertDecision() {
        assertTrue(
            decideFor(
                stored(false, false, false)
            ).isEmpty()
        );
    }

    @Test
    void completedScoreThirtyProducesNoAlertDecision() {
        assertTrue(
            decideFor(
                stored(false, true, false)
            ).isEmpty()
        );
    }

    @Test
    void unknownEvaluationIsRejected() {
        when(repository.findById(EVALUATION_ID))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> service.decide(EVALUATION_ID)
        );
    }

    @Test
    void nullEvaluationIdIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.decide(null)
        );

        verifyNoInteractions(repository);
    }

    @Test
    void forgedStoredScoreIsRejected() {
        var valid = stored(true, false, false);

        var forged = new StoredFraudEvaluation(
            valid.evaluationId(),
            valid.transactionId(),
            valid.evaluatedAt(),
            new BigDecimal("100.0000"),
            "HIGH",
            valid.riskExplanation(),
            valid.ruleOutcomes()
        );

        assertThrows(
            IllegalStateException.class,
            () -> decideFor(forged)
        );
    }

    @Test
    void incompleteStoredRulesAreRejected() {
        var valid = stored(true, false, false);

        var incomplete = new StoredFraudEvaluation(
            valid.evaluationId(),
            valid.transactionId(),
            valid.evaluatedAt(),
            valid.riskScore(),
            valid.riskCategoryCode(),
            valid.riskExplanation(),
            valid.ruleOutcomes().subList(0, 2)
        );

        assertThrows(
            IllegalStateException.class,
            () -> decideFor(incomplete)
        );
    }
}
