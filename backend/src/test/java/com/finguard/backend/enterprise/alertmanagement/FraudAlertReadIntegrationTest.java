
package com.finguard.enterprise.alertmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationPersistenceService;
import com.finguard.enterprise.fraudevaluation
    .FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation
    .FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.riskscoring
    .RiskScoringService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class FraudAlertReadIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RiskScoringService scoringService;

    @Autowired
    private FraudEvaluationPersistenceService persistenceService;

    @Autowired
    private AlertUniquenessService alertService;

    @Autowired
    private FraudAlertReadService readService;

    private record Fixture(
        UUID alertId,
        UUID evaluationId,
        UUID transactionId
    ) {}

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
            code + (triggered
                ? " triggered."
                : " did not trigger.")
        );
    }

    private Fixture createAlert(
            boolean high,
            boolean velocity,
            boolean offHours) {

        UUID transactionId = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            )
            VALUES (
                :id,
                :source,
                'SYNTH-ALERT-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "SYNTH-ALERT-" + transactionId)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        var assessment = scoringService.assess(
            new RuleSetResult(
                transactionId,
                List.of(
                    outcome(
                        "HIGH_AMOUNT_BAM",
                        high,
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

        UUID evaluationId =
            persistenceService.saveCompleted(assessment);

        var created = alertService
            .createIfQualified(evaluationId)
            .orElseThrow();

        return new Fixture(
            created.alertId(),
            evaluationId,
            transactionId
        );
    }

    @Test
    void listIncludesStoredAlert() {

        Fixture fixture = createAlert(true, false, true);

        var summary = readService.findRecent()
            .stream()
            .filter(item ->
                item.alertId().equals(fixture.alertId())
            )
            .findFirst()
            .orElseThrow();

        assertEquals(
            fixture.evaluationId(),
            summary.evaluationId()
        );

        assertEquals(
            fixture.transactionId(),
            summary.transactionId()
        );

        assertEquals("NEW", summary.statusCode());
        assertEquals("ELEVATED", summary.severityCode());

        assertEquals(
            new BigDecimal("70.0000"),
            summary.riskScore()
        );

        assertEquals("HIGH", summary.riskCategoryCode());
    }

    @Test
    void detailsIncludeTransactionAndThreeRules() {

        Fixture fixture = createAlert(true, false, true);

        var details = readService
            .findById(fixture.alertId())
            .orElseThrow();

        assertEquals(
            fixture.transactionId(),
            details.transactionId()
        );

        assertEquals(
            "BAM",
            details.currencyCode()
        );

        assertEquals(
            new BigDecimal("15000.0000"),
            details.amount()
        );

        assertNotNull(details.transactionTimestamp());

        assertEquals(
            fixture.evaluationId(),
            details.evaluation().evaluationId()
        );

        assertEquals(
            3,
            details.evaluation().ruleOutcomes().size()
        );

        assertTrue(
            details.evaluation().ruleOutcomes()
                .stream()
                .anyMatch(rule ->
                    rule.ruleCode().equals("HIGH_AMOUNT_BAM")
                    && rule.triggered()
                )
        );

        assertNotNull(
            details.evaluation().riskExplanation()
        );
    }

    @Test
    void criticalAlertHasCorrectSeverity() {

        Fixture fixture = createAlert(true, true, false);

        var details = readService
            .findById(fixture.alertId())
            .orElseThrow();

        assertEquals(
            "CRITICAL",
            details.severityCode()
        );

        assertEquals(
            "HIGH",
            details.evaluation().riskCategoryCode()
        );

        assertEquals(
            new BigDecimal("80.0000"),
            details.evaluation().riskScore()
        );
    }

    @Test
    void nonexistentAlertReturnsEmpty() {

        assertTrue(
            readService.findById(UUID.randomUUID())
                .isEmpty()
        );
    }

    @Test
    void readingDoesNotModifyAlert() {

        Fixture fixture = createAlert(true, false, false);

        var before = readService
            .findById(fixture.alertId())
            .orElseThrow();

        readService.findRecent();
        readService.findById(fixture.alertId());

        var after = readService
            .findById(fixture.alertId())
            .orElseThrow();

        assertEquals(before, after);
    }
}
