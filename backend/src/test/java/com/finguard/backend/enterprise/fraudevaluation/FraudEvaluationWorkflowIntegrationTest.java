
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement.AlertUniquenessService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@TestPropertySource(properties = {
    "finguard.fraud-evaluation.scanner-enabled=false"
})
class FraudEvaluationWorkflowIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private FraudEvaluationProcessingService workflow;

    @MockitoSpyBean
    private AlertUniquenessService alertService;

    private final List<UUID> testTransactions =
        new ArrayList<>();

    private UUID createTransaction(
            String amount,
            String currency) {

        UUID id = UUID.randomUUID();
        testTransactions.add(id);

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
                :destination,
                :amount,
                :currency,
                :timestamp
            )
            """)
            .param("id", id)
            .param("source", "TASK055-WF-" + id)
            .param("destination", "TASK055-WF-DEST")
            .param("amount", new BigDecimal(amount))
            .param("currency", currency)
            .param(
                "timestamp",
                OffsetDateTime.parse(
                    "2026-11-03T12:00:00Z"
                )
            )
            .update();

        return id;
    }

    private long countEvaluations(UUID id) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_evaluation
            WHERE transaction_id = :id
            """)
            .param("id", id)
            .query(Long.class)
            .single();
    }

    private long countRuleResults(UUID id) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.rule_evaluation
            WHERE evaluation_id IN (
                SELECT id
                FROM finguard.fraud_evaluation
                WHERE transaction_id = :id
            )
            """)
            .param("id", id)
            .query(Long.class)
            .single();
    }

    private long countAlerts(UUID id) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_alert
            WHERE evaluation_id IN (
                SELECT id
                FROM finguard.fraud_evaluation
                WHERE transaction_id = :id
            )
            """)
            .param("id", id)
            .query(Long.class)
            .single();
    }

    @Test
    void qualifyingTransactionCreatesEvaluationRulesAndAlert() {

        UUID id = createTransaction("15000.0000", "BAM");

        var result = workflow
            .processPendingTransaction(id)
            .orElseThrow();

        assertEquals(id, result.transactionId());
        assertNotNull(result.evaluationId());
        assertNotNull(result.alertId());

        assertEquals(1L, countEvaluations(id));
        assertEquals(3L, countRuleResults(id));
        assertEquals(1L, countAlerts(id));

        BigDecimal storedScore = jdbcClient.sql("""
            SELECT risk_score
            FROM finguard.fraud_evaluation
            WHERE transaction_id = :id
            """)
            .param("id", id)
            .query(BigDecimal.class)
            .single();

        assertEquals(
            0,
            storedScore.compareTo(
                new BigDecimal("50.0000")
            )
        );

        String severity = jdbcClient.sql("""
            SELECT severity_code
            FROM finguard.fraud_alert
            WHERE evaluation_id = :evaluationId
            """)
            .param("evaluationId", result.evaluationId())
            .query(String.class)
            .single();

        assertEquals("ELEVATED", severity);
    }

    @Test
    void lowRiskTransactionCreatesNoAlert() {

        UUID id = createTransaction("500.0000", "BAM");

        var result = workflow
            .processPendingTransaction(id)
            .orElseThrow();

        assertNotNull(result.evaluationId());
        assertNull(result.alertId());

        assertEquals(1L, countEvaluations(id));
        assertEquals(3L, countRuleResults(id));
        assertEquals(0L, countAlerts(id));
    }

    @Test
    void completedTransactionCannotBeReevaluated() {

        UUID id = createTransaction("15000.0000", "BAM");

        assertTrue(
            workflow.processPendingTransaction(id).isPresent()
        );

        assertTrue(
            workflow.processPendingTransaction(id).isEmpty()
        );

        assertEquals(1L, countEvaluations(id));
        assertEquals(3L, countRuleResults(id));
        assertEquals(1L, countAlerts(id));
    }

    @Test
    void ineligibleTransactionIsNotProcessed() {

        UUID id = createTransaction("15000.0000", "EUR");

        assertTrue(
            workflow.processPendingTransaction(id).isEmpty()
        );

        assertEquals(0L, countEvaluations(id));
        assertEquals(0L, countRuleResults(id));
        assertEquals(0L, countAlerts(id));
    }

    @Test
    void alertFailureRollsBackEvaluationAndAllRules() {

        UUID id = createTransaction("15000.0000", "BAM");

        // Simulate failure after evaluation persistence,
        // before alert creation can complete.
        doThrow(new IllegalStateException(
            "Simulated alert persistence failure"
        ))
            .when(alertService)
            .createIfQualified(any(UUID.class));

        assertThrows(
            IllegalStateException.class,
            () -> workflow.processPendingTransaction(id)
        );

        assertEquals(0L, countEvaluations(id));
        assertEquals(0L, countRuleResults(id));
        assertEquals(0L, countAlerts(id));
    }

    @Test
    void concurrentProcessingCreatesOnlyOneEvaluation()
            throws Exception {

        UUID id = createTransaction("15000.0000", "BAM");

        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);

        try {
            var first = executor.submit(() -> {
                start.await();

                return workflow.processPendingTransaction(id);
            });

            var second = executor.submit(() -> {
                start.await();

                return workflow.processPendingTransaction(id);
            });

            start.countDown();

            Optional<FraudEvaluationProcessingService.ProcessingResult>
                firstResult = first.get(20, TimeUnit.SECONDS);

            Optional<FraudEvaluationProcessingService.ProcessingResult>
                secondResult = second.get(20, TimeUnit.SECONDS);

            int successfulClaims =
                (firstResult.isPresent() ? 1 : 0)
                + (secondResult.isPresent() ? 1 : 0);

            assertEquals(1, successfulClaims);

            assertEquals(1L, countEvaluations(id));
            assertEquals(3L, countRuleResults(id));
            assertEquals(1L, countAlerts(id));

        } finally {
            executor.shutdownNow();
        }
    }

    @AfterEach
    void cleanup() {

        // Delete test fixtures in FK dependency order.
        // Existing application records are not touched.
        for (UUID id : testTransactions) {

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_alert
                WHERE evaluation_id IN (
                    SELECT id
                    FROM finguard.fraud_evaluation
                    WHERE transaction_id = :id
                )
                """)
                .param("id", id)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.rule_evaluation
                WHERE evaluation_id IN (
                    SELECT id
                    FROM finguard.fraud_evaluation
                    WHERE transaction_id = :id
                )
                """)
                .param("id", id)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_evaluation
                WHERE transaction_id = :id
                """)
                .param("id", id)
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.synthetic_transaction
                WHERE id = :id
                """)
                .param("id", id)
                .update();
        }

        testTransactions.clear();
    }
}
