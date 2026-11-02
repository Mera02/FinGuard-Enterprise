
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository.StoredFraudEvaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FraudEvaluationReviewService {

    private final JdbcClient jdbcClient;
    private final JdbcFraudEvaluationRepository repository;

    public FraudEvaluationReviewService(
            JdbcClient jdbcClient,
            JdbcFraudEvaluationRepository repository) {

        this.jdbcClient = jdbcClient;
        this.repository = repository;
    }

    public record EvaluationSummary(
        UUID evaluationId,
        UUID transactionId,
        Instant evaluatedAt,
        BigDecimal riskScore,
        String riskCategoryCode,
        String riskExplanation
    ) {}

    @Transactional(readOnly = true)
    public List<EvaluationSummary> findRecent() {

        return jdbcClient.sql("""
            SELECT
                id,
                transaction_id,
                evaluated_at,
                risk_score,
                risk_category_code,
                risk_explanation
            FROM finguard.fraud_evaluation
            ORDER BY evaluated_at DESC, id DESC
            LIMIT 100
            """)
            .query((rs, rowNum) ->
                new EvaluationSummary(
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
                    rs.getString("risk_explanation")
                )
            )
            .list();
    }

    @Transactional(readOnly = true)
    public Optional<StoredFraudEvaluation> findById(
            UUID evaluationId) {

        if (evaluationId == null) {
            throw new IllegalArgumentException(
                "Evaluation ID is required"
            );
        }

        return repository.findById(evaluationId);
    }
}
