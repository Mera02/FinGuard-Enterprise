
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.riskscoring
    .RiskScoringService.RiskAssessment;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcFraudEvaluationRepository {

    private final JdbcClient jdbcClient;

    public JdbcFraudEvaluationRepository(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record StoredFraudEvaluation(
            UUID evaluationId,
            UUID transactionId,
            Instant evaluatedAt,
            BigDecimal riskScore,
            String riskCategoryCode,
            String riskExplanation,
            List<FraudRuleOutcome> ruleOutcomes) {

        public StoredFraudEvaluation {
            ruleOutcomes = List.copyOf(ruleOutcomes);
        }
    }

    public UUID insert(RiskAssessment assessment) {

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
                :evaluatedAt,
                :riskScore,
                :riskCategory,
                :riskExplanation
            )
            RETURNING id
            """)
            .param(
                "transactionId",
                assessment.transactionId()
            )
            .param(
                "evaluatedAt",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .param(
                "riskScore",
                assessment.riskScore()
            )
            .param(
                "riskCategory",
                assessment.riskCategoryCode()
            )
            .param(
                "riskExplanation",
                assessment.riskExplanation()
            )
            .query(UUID.class)
            .single();

        for (FraudRuleOutcome outcome :
                assessment.ruleOutcomes()) {

            jdbcClient.sql("""
                INSERT INTO finguard.rule_evaluation (
                    evaluation_id,
                    rule_identifier,
                    triggered,
                    explanation,
                    score_contribution
                )
                VALUES (
                    :evaluationId,
                    :ruleIdentifier,
                    :triggered,
                    :explanation,
                    :contribution
                )
                """)
                .param(
                    "evaluationId",
                    evaluationId
                )
                .param(
                    "ruleIdentifier",
                    outcome.ruleCode()
                )
                .param(
                    "triggered",
                    outcome.triggered()
                )
                .param(
                    "explanation",
                    outcome.explanation()
                )
                .param(
                    "contribution",
                    outcome.scoreContribution()
                )
                .update();
        }

        return evaluationId;
    }

    public Optional<StoredFraudEvaluation> findById(
            UUID evaluationId) {

        return jdbcClient.sql("""
            SELECT
                id,
                transaction_id,
                evaluated_at,
                risk_score,
                risk_category_code,
                risk_explanation
            FROM finguard.fraud_evaluation
            WHERE id = :evaluationId
            """)
            .param("evaluationId", evaluationId)
            .query((rs, rowNum) ->
                new StoredFraudEvaluation(
                    rs.getObject("id", UUID.class),
                    rs.getObject(
                        "transaction_id",
                        UUID.class
                    ),
                    rs.getObject(
                        "evaluated_at",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getBigDecimal("risk_score"),
                    rs.getString("risk_category_code"),
                    rs.getString("risk_explanation"),
                    List.of()
                )
            )
            .optional()
            .map(stored -> new StoredFraudEvaluation(
                stored.evaluationId(),
                stored.transactionId(),
                stored.evaluatedAt(),
                stored.riskScore(),
                stored.riskCategoryCode(),
                stored.riskExplanation(),
                findRuleOutcomes(evaluationId)
            ));
    }

    private List<FraudRuleOutcome> findRuleOutcomes(
            UUID evaluationId) {

        return jdbcClient.sql("""
            SELECT
                rule_identifier,
                triggered,
                score_contribution,
                explanation
            FROM finguard.rule_evaluation
            WHERE evaluation_id = :evaluationId
            ORDER BY
                CASE rule_identifier
                    WHEN 'HIGH_AMOUNT_BAM' THEN 1
                    WHEN 'SOURCE_VELOCITY_60M' THEN 2
                    WHEN 'OFF_HOURS_UTC' THEN 3
                    ELSE 4
                END
            """)
            .param("evaluationId", evaluationId)
            .query((rs, rowNum) ->
                new FraudRuleOutcome(
                    rs.getString("rule_identifier"),
                    rs.getBoolean("triggered"),
                    rs.getBigDecimal(
                        "score_contribution"
                    ),
                    rs.getString("explanation")
                )
            )
            .list();
    }
}
