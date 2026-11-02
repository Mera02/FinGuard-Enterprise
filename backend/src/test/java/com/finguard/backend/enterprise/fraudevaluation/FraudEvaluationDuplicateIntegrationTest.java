
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationPersistenceService.AlreadyEvaluatedException;

import com.finguard.enterprise.fraudevaluation
    .FraudRuleSetService.RuleSetResult;

import com.finguard.enterprise.riskscoring
    .RiskScoringService;

import com.finguard.enterprise.riskscoring
    .RiskScoringService.RiskAssessment;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
class FraudEvaluationDuplicateIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RiskScoringService scoringService;

    @Autowired
    private FraudEvaluationPersistenceService service;

    private UUID insertTransaction() {

        UUID id = UUID.randomUUID();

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
                'SYNTH-CONC-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", id)
            .param("source", "SYNTH-CONC-" + id)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        return id;
    }

    private RiskAssessment assessment(UUID transactionId) {

        return scoringService.assess(
            new RuleSetResult(
                transactionId,
                List.of(
                    new FraudRuleOutcome(
                        "HIGH_AMOUNT_BAM",
                        true,
                        new BigDecimal("50.0000"),
                        "High amount threshold met."
                    ),
                    new FraudRuleOutcome(
                        "SOURCE_VELOCITY_60M",
                        false,
                        new BigDecimal("0.0000"),
                        "Velocity threshold not met."
                    ),
                    new FraudRuleOutcome(
                        "OFF_HOURS_UTC",
                        false,
                        new BigDecimal("0.0000"),
                        "Outside UTC off-hours."
                    )
                )
            )
        );
    }

    private long evaluationCount(UUID transactionId) {

        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_evaluation
            WHERE transaction_id = :transactionId
            """)
            .param("transactionId", transactionId)
            .query(Long.class)
            .single();
    }

    private long ruleCount(UUID transactionId) {

        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.rule_evaluation re
            JOIN finguard.fraud_evaluation fe
              ON fe.id = re.evaluation_id
            WHERE fe.transaction_id = :transactionId
            """)
            .param("transactionId", transactionId)
            .query(Long.class)
            .single();
    }

    private void cleanup(UUID transactionId) {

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

    @Test
    void repeatedEvaluationIsRejected() {

        UUID transactionId = insertTransaction();

        try {
            RiskAssessment input = assessment(transactionId);

            UUID firstId = service.saveCompleted(input);

            assertNotNull(firstId);

            assertThrows(
                AlreadyEvaluatedException.class,
                () -> service.saveCompleted(input)
            );

            assertEquals(1L, evaluationCount(transactionId));
            assertEquals(3L, ruleCount(transactionId));

        } finally {
            cleanup(transactionId);
        }
    }

    @Test
    void competingEvaluationsProduceOneCompletedResult()
            throws Exception {

        UUID transactionId = insertTransaction();

        ExecutorService executor =
            Executors.newFixedThreadPool(2);

        try {
            RiskAssessment input = assessment(transactionId);

            CountDownLatch start = new CountDownLatch(1);

            Callable<Boolean> attempt = () -> {
                start.await();

                try {
                    service.saveCompleted(input);
                    return true;
                } catch (AlreadyEvaluatedException ex) {
                    return false;
                }
            };

            Future<Boolean> first =
                executor.submit(attempt);

            Future<Boolean> second =
                executor.submit(attempt);

            start.countDown();

            boolean firstSucceeded =
                first.get(20, TimeUnit.SECONDS);

            boolean secondSucceeded =
                second.get(20, TimeUnit.SECONDS);

            // Exactly one competing attempt must succeed.
            assertNotEquals(
                firstSucceeded,
                secondSucceeded
            );

            assertEquals(1L, evaluationCount(transactionId));
            assertEquals(3L, ruleCount(transactionId));

        } finally {
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            cleanup(transactionId);
        }
    }

    @Test
    void rejectedAttemptDoesNotPreventValidFirstEvaluation() {

        UUID transactionId = insertTransaction();

        try {
            RiskAssessment valid = assessment(transactionId);

            RiskAssessment invalid = new RiskAssessment(
                transactionId,
                new BigDecimal("100.0000"),
                "HIGH",
                valid.riskExplanation(),
                valid.ruleOutcomes()
            );

            assertThrows(
                IllegalArgumentException.class,
                () -> service.saveCompleted(invalid)
            );

            assertEquals(0L, evaluationCount(transactionId));

            UUID evaluationId =
                service.saveCompleted(valid);

            assertNotNull(evaluationId);

            assertEquals(1L, evaluationCount(transactionId));
            assertEquals(3L, ruleCount(transactionId));

        } finally {
            cleanup(transactionId);
        }
    }
}
