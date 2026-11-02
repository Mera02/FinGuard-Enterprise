
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
class FraudEvaluationReviewIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private FraudEvaluationReviewService service;

    private UUID createFixture() {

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
                'SYNTH-REVIEW-SOURCE',
                'SYNTH-REVIEW-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", transactionId)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        UUID evaluationId = jdbcClient.sql("""
            INSERT INTO finguard.fraud_evaluation (
                transaction_id,
                evaluated_at,
                risk_score,
                risk_category_code,
                risk_explanation
            )
            VALUES (
                :transactionId,
                CURRENT_TIMESTAMP,
                70.0000,
                'HIGH',
                'Integration test risk assessment'
            )
            RETURNING id
            """)
            .param("transactionId", transactionId)
            .query(UUID.class)
            .single();

        insertRule(
            evaluationId,
            "HIGH_AMOUNT_BAM",
            true,
            "50.0000"
        );

        insertRule(
            evaluationId,
            "SOURCE_VELOCITY_60M",
            false,
            "0.0000"
        );

        insertRule(
            evaluationId,
            "OFF_HOURS_UTC",
            true,
            "20.0000"
        );

        return evaluationId;
    }

    private void insertRule(
            UUID evaluationId,
            String code,
            boolean triggered,
            String contribution) {

        jdbcClient.sql("""
            INSERT INTO finguard.rule_evaluation (
                evaluation_id,
                rule_identifier,
                triggered,
                score_contribution,
                explanation
            )
            VALUES (
                :evaluationId,
                :code,
                :triggered,
                :contribution,
                :explanation
            )
            """)
            .param("evaluationId", evaluationId)
            .param("code", code)
            .param("triggered", triggered)
            .param(
                "contribution",
                new BigDecimal(contribution)
            )
            .param(
                "explanation",
                code + " test explanation"
            )
            .update();
    }

    @Test
    void recentListContainsStoredEvaluation() {

        UUID evaluationId = createFixture();

        var results = service.findRecent();

        assertTrue(
            results.stream().anyMatch(item ->
                item.evaluationId().equals(evaluationId)
            )
        );
    }

    @Test
    void detailsIncludeAllThreeStoredRuleOutcomes() {

        UUID evaluationId = createFixture();

        var stored = service.findById(evaluationId)
            .orElseThrow();

        assertEquals(
            new BigDecimal("70.0000"),
            stored.riskScore()
        );

        assertEquals(
            "HIGH",
            stored.riskCategoryCode()
        );

        assertEquals(
            3,
            stored.ruleOutcomes().size()
        );

        assertEquals(
            "HIGH_AMOUNT_BAM",
            stored.ruleOutcomes().get(0).ruleCode()
        );

        assertEquals(
            "SOURCE_VELOCITY_60M",
            stored.ruleOutcomes().get(1).ruleCode()
        );

        assertEquals(
            "OFF_HOURS_UTC",
            stored.ruleOutcomes().get(2).ruleCode()
        );
    }

    @Test
    void unknownEvaluationReturnsEmptyResult() {

        assertTrue(
            service.findById(UUID.randomUUID())
                .isEmpty()
        );
    }

    @Test
    void reviewDoesNotModifyStoredRecords() {

        UUID evaluationId = createFixture();

        var before = service.findById(evaluationId)
            .orElseThrow();

        service.findRecent();
        service.findById(evaluationId);

        var after = service.findById(evaluationId)
            .orElseThrow();

        assertEquals(before, after);
    }
}
