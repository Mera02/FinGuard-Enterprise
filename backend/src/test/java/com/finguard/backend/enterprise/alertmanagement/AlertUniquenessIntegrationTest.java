
package com.finguard.enterprise.alertmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement
    .AlertUniquenessService.AlertCreationResult;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
class AlertUniquenessIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RiskScoringService scoringService;

    @Autowired
    private FraudEvaluationPersistenceService persistenceService;

    @Autowired
    private AlertUniquenessService alertService;

    private final List<UUID> transactions =
        new ArrayList<>();

    private record Fixture(
        UUID transactionId,
        UUID evaluationId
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

    private Fixture fixture(
            boolean high,
            boolean velocity,
            boolean offHours) {

        UUID transactionId = UUID.randomUUID();
        transactions.add(transactionId);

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

        return new Fixture(transactionId, evaluationId);
    }

    private long countAlerts(UUID evaluationId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_alert
            WHERE evaluation_id = :evaluationId
            """)
            .param("evaluationId", evaluationId)
            .query(Long.class)
            .single();
    }

    @AfterEach
    void cleanup() {
        for (UUID transactionId : transactions) {

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_alert
                WHERE evaluation_id IN (
                    SELECT id
                    FROM finguard.fraud_evaluation
                    WHERE transaction_id = :transactionId
                )
                """)
                .param("transactionId", transactionId)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.rule_evaluation
                WHERE evaluation_id IN (
                    SELECT id
                    FROM finguard.fraud_evaluation
                    WHERE transaction_id = :transactionId
                )
                """)
                .param("transactionId", transactionId)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_evaluation
                WHERE transaction_id = :transactionId
                """)
                .param("transactionId", transactionId)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.synthetic_transaction
                WHERE id = :transactionId
                """)
                .param("transactionId", transactionId)
                .update();
        }
    }

    @Test
    void repeatedProcessingReturnsTheSameAlert() {
        Fixture f = fixture(true, false, false);

        AlertCreationResult first = alertService
            .createIfQualified(f.evaluationId())
            .orElseThrow();

        AlertCreationResult second = alertService
            .createIfQualified(f.evaluationId())
            .orElseThrow();

        assertTrue(first.created());
        assertFalse(second.created());

        assertEquals(first.alertId(), second.alertId());
        assertEquals("ELEVATED", first.severityCode());
        assertEquals(1L, countAlerts(f.evaluationId()));
    }

    @Test
    void distinctEvaluationsReceiveDistinctAlerts() {
        Fixture first = fixture(true, true, false);
        Fixture second = fixture(true, false, true);

        var alertOne = alertService
            .createIfQualified(first.evaluationId())
            .orElseThrow();

        var alertTwo = alertService
            .createIfQualified(second.evaluationId())
            .orElseThrow();

        assertNotEquals(
            alertOne.alertId(),
            alertTwo.alertId()
        );

        assertEquals("CRITICAL", alertOne.severityCode());
        assertEquals("ELEVATED", alertTwo.severityCode());
    }

    @Test
    void nonqualifyingEvaluationCreatesNoAlert() {
        Fixture f = fixture(false, false, true);

        assertTrue(
            alertService.createIfQualified(f.evaluationId())
                .isEmpty()
        );

        assertEquals(0L, countAlerts(f.evaluationId()));
    }

    @Test
    void concurrentProcessingCreatesExactlyOneAlert()
            throws Exception {

        Fixture f = fixture(true, true, false);

        var executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Callable<AlertCreationResult> attempt = () -> {
                start.await();

                return alertService
                    .createIfQualified(f.evaluationId())
                    .orElseThrow();
            };

            var first = executor.submit(attempt);
            var second = executor.submit(attempt);

            start.countDown();

            AlertCreationResult one =
                first.get(20, TimeUnit.SECONDS);

            AlertCreationResult two =
                second.get(20, TimeUnit.SECONDS);

            assertEquals(one.alertId(), two.alertId());
            assertNotEquals(one.created(), two.created());

            assertEquals(1L, countAlerts(f.evaluationId()));

        } finally {
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void databaseConstraintRejectsDirectDuplicate() {
        Fixture f = fixture(true, false, false);

        alertService.createIfQualified(f.evaluationId())
            .orElseThrow();

        assertThrows(
            DataIntegrityViolationException.class,
            () -> jdbcClient.sql("""
                INSERT INTO finguard.fraud_alert (
                    evaluation_id,
                    status_code,
                    severity_code
                )
                VALUES (
                    :evaluationId,
                    'NEW',
                    'ELEVATED'
                )
                """)
                .param("evaluationId", f.evaluationId())
                .update()
        );

        assertEquals(1L, countAlerts(f.evaluationId()));
    }
}
