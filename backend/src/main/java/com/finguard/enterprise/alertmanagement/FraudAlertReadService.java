
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.fraudevaluation
    .JdbcFraudEvaluationRepository;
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
public class FraudAlertReadService {

    private final JdbcClient jdbcClient;
    private final JdbcFraudEvaluationRepository evaluationRepository;

    public FraudAlertReadService(
            JdbcClient jdbcClient,
            JdbcFraudEvaluationRepository evaluationRepository) {

        this.jdbcClient = jdbcClient;
        this.evaluationRepository = evaluationRepository;
    }

    public record AlertSummary(
            UUID alertId,
            UUID evaluationId,
            UUID transactionId,
            String statusCode,
            String severityCode,
            Instant createdAt,
            BigDecimal riskScore,
            String riskCategoryCode) {
    }

    public record AlertDetails(
            UUID alertId,
            UUID evaluationId,
            UUID transactionId,
            String statusCode,
            String severityCode,
            Instant createdAt,
            String sourceAccountIdentifier,
            String destinationAccountIdentifier,
            BigDecimal amount,
            String currencyCode,
            Instant transactionTimestamp,
            StoredFraudEvaluation evaluation) {
    }

    private record AlertRow(
            UUID alertId,
            UUID evaluationId,
            UUID transactionId,
            String statusCode,
            String severityCode,
            Instant createdAt,
            String sourceAccountIdentifier,
            String destinationAccountIdentifier,
            BigDecimal amount,
            String currencyCode,
            Instant transactionTimestamp) {
    }

    @Transactional(readOnly = true)
    public List<AlertSummary> findRecent() {

        return jdbcClient.sql("""
            SELECT
                a.id AS alert_id,
                a.evaluation_id,
                fe.transaction_id,
                a.status_code,
                a.severity_code,
                a.created_at,
                fe.risk_score,
                fe.risk_category_code
            FROM finguard.fraud_alert a
            JOIN finguard.fraud_evaluation fe
              ON fe.id = a.evaluation_id
            ORDER BY a.created_at DESC, a.id DESC
            LIMIT 100
            """)
            .query((rs, rowNum) ->
                new AlertSummary(
                    rs.getObject("alert_id", UUID.class),
                    rs.getObject("evaluation_id", UUID.class),
                    rs.getObject("transaction_id", UUID.class),
                    rs.getString("status_code"),
                    rs.getString("severity_code"),
                    rs.getObject(
                        "created_at",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getBigDecimal("risk_score"),
                    rs.getString("risk_category_code")
                )
            )
            .list();
    }

    @Transactional(readOnly = true)
    public Optional<AlertDetails> findById(UUID alertId) {

        if (alertId == null) {
            throw new IllegalArgumentException(
                "Alert ID is required"
            );
        }

        Optional<AlertRow> row = jdbcClient.sql("""
            SELECT
                a.id AS alert_id,
                a.evaluation_id,
                fe.transaction_id,
                a.status_code,
                a.severity_code,
                a.created_at,
                t.source_account_identifier,
                t.destination_account_identifier,
                t.amount,
                t.currency_code,
                t.transaction_timestamp
            FROM finguard.fraud_alert a
            JOIN finguard.fraud_evaluation fe
              ON fe.id = a.evaluation_id
            JOIN finguard.synthetic_transaction t
              ON t.id = fe.transaction_id
            WHERE a.id = :alertId
            """)
            .param("alertId", alertId)
            .query((rs, rowNum) ->
                new AlertRow(
                    rs.getObject("alert_id", UUID.class),
                    rs.getObject("evaluation_id", UUID.class),
                    rs.getObject("transaction_id", UUID.class),
                    rs.getString("status_code"),
                    rs.getString("severity_code"),
                    rs.getObject(
                        "created_at",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getString("source_account_identifier"),
                    rs.getString("destination_account_identifier"),
                    rs.getBigDecimal("amount"),
                    rs.getString("currency_code"),
                    rs.getObject(
                        "transaction_timestamp",
                        OffsetDateTime.class
                    ).toInstant()
                )
            )
            .optional();

        return row.map(alert -> {

            StoredFraudEvaluation evaluation =
                evaluationRepository
                    .findById(alert.evaluationId())
                    .orElseThrow(() ->
                        new IllegalStateException(
                            "Linked fraud evaluation is missing"
                        )
                    );

            return new AlertDetails(
                alert.alertId(),
                alert.evaluationId(),
                alert.transactionId(),
                alert.statusCode(),
                alert.severityCode(),
                alert.createdAt(),
                alert.sourceAccountIdentifier(),
                alert.destinationAccountIdentifier(),
                alert.amount(),
                alert.currencyCode(),
                alert.transactionTimestamp(),
                evaluation
            );
        });
    }
}
