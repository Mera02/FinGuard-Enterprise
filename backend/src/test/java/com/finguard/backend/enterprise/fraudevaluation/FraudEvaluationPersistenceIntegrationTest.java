
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;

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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class FraudEvaluationPersistenceIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RiskScoringService riskScoringService;

    @Autowired
    private FraudEvaluationPersistenceService persistenceService;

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
                'SYNTH-PERSIST-SOURCE',
                'SYNTH-PERSIST-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", id)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        return id;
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

    private RiskAssessment assessment(
            UUID transactionId,
            boolean high,
            boolean velocity,
            boolean offHours) {

        return riskScoringService.assess(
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
    }

    @Test
    void completedEvaluationAndThreeRulesArePersisted() {

        UUID transactionId = insertTransaction();

        RiskAssessment input = assessment(
            transactionId,
            true,
            false,
            true
        );

        UUID evaluationId =
            persistenceService.saveCompleted(input);

        var saved = persistenceService
            .findById(evaluationId)
            .orElseThrow();

        assertEquals(
            transactionId,
            saved.transactionId()
        );

        assertEquals(
            new BigDecimal("70.0000"),
            saved.riskScore()
        );

        assertEquals(
            "HIGH",
            saved.riskCategoryCode()
        );

        assertEquals(
            input.riskExplanation(),
            saved.riskExplanation()
        );

        assertEquals(
            input.ruleOutcomes(),
            saved.ruleOutcomes()
        );

        assertNotNull(saved.evaluatedAt());

        Long ruleCount = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.rule_evaluation
            WHERE evaluation_id = :evaluationId
            """)
            .param("evaluationId", evaluationId)
            .query(Long.class)
            .single();

        assertEquals(3L, ruleCount);
    }

    @Test
    void noTriggeredRulesAreStoredAsZeroLow() {

        UUID transactionId = insertTransaction();

        UUID evaluationId =
            persistenceService.saveCompleted(
                assessment(
                    transactionId,
                    false,
                    false,
                    false
                )
            );

        var saved = persistenceService
            .findById(evaluationId)
            .orElseThrow();

        assertEquals(
            new BigDecimal("0.0000"),
            saved.riskScore()
        );

        assertEquals(
            "LOW",
            saved.riskCategoryCode()
        );

        assertEquals(
            3,
            saved.ruleOutcomes().size()
        );

        assertTrue(
            saved.ruleOutcomes().stream()
                .noneMatch(FraudRuleOutcome::triggered)
        );
    }

    @Test
    void forgedRiskAssessmentIsRejectedBeforePersistence() {

        UUID transactionId = insertTransaction();

        RiskAssessment valid = assessment(
            transactionId,
            true,
            false,
            false
        );

        RiskAssessment forged = new RiskAssessment(
            transactionId,
            new BigDecimal("100.0000"),
            "HIGH",
            valid.riskExplanation(),
            valid.ruleOutcomes()
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> persistenceService.saveCompleted(forged)
        );

        Long count = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_evaluation
            WHERE transaction_id = :transactionId
            """)
            .param("transactionId", transactionId)
            .query(Long.class)
            .single();

        assertEquals(0L, count);
    }

    @Test
    void nonexistentTransactionCannotReceiveEvaluation() {

        UUID nonexistentTransactionId =
            UUID.randomUUID();

        RiskAssessment input = assessment(
            nonexistentTransactionId,
            true,
            false,
            false
        );

        assertThrows(
            DataAccessException.class,
            () -> persistenceService.saveCompleted(input)
        );
    }
}
