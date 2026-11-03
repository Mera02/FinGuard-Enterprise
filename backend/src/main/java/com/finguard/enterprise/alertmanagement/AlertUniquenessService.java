
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.alertmanagement
    .AlertDecisionService.AlertDecision;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlertUniquenessService {

    private final JdbcClient jdbcClient;
    private final AlertDecisionService decisionService;

    public AlertUniquenessService(
            JdbcClient jdbcClient,
            AlertDecisionService decisionService) {
        this.jdbcClient = jdbcClient;
        this.decisionService = decisionService;
    }

    public record AlertCreationResult(
        UUID alertId,
        UUID evaluationId,
        String severityCode,
        boolean created
    ) {}

    private record ExistingAlert(
        UUID id,
        String severityCode
    ) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<AlertCreationResult> createIfQualified(
            UUID evaluationId) {

        if (evaluationId == null) {
            throw new IllegalArgumentException(
                "Evaluation ID is required"
            );
        }

        // Serialize concurrent attempts for the same
        // completed evaluation.
        jdbcClient.sql("""
            SELECT id
            FROM finguard.fraud_evaluation
            WHERE id = :evaluationId
            FOR UPDATE
            """)
            .param("evaluationId", evaluationId)
            .query(UUID.class)
            .optional()
            .orElseThrow(() ->
                new IllegalArgumentException(
                    "Completed fraud evaluation not found"
                )
            );

        // The approved decision service validates
        // stored rule outcomes and risk score.
        Optional<AlertDecision> decision =
            decisionService.decide(evaluationId);

        if (decision.isEmpty()) {
            return Optional.empty();
        }

        AlertDecision approved = decision.orElseThrow();

        // Database uniqueness is the final safeguard.
        // Never overwrite an existing alert's status.
        Optional<UUID> insertedId = jdbcClient.sql("""
            INSERT INTO finguard.fraud_alert (
                evaluation_id,
                status_code,
                severity_code
            )
            VALUES (
                :evaluationId,
                :status,
                :severity
            )
            ON CONFLICT (evaluation_id) DO NOTHING
            RETURNING id
            """)
            .param("evaluationId", evaluationId)
            .param("status", approved.initialStatusCode())
            .param("severity", approved.severityCode())
            .query(UUID.class)
            .optional();

        if (insertedId.isPresent()) {
            return Optional.of(
                new AlertCreationResult(
                    insertedId.orElseThrow(),
                    evaluationId,
                    approved.severityCode(),
                    true
                )
            );
        }

        // Repeated processing returns the existing alert.
        ExistingAlert existing = jdbcClient.sql("""
            SELECT id, severity_code
            FROM finguard.fraud_alert
            WHERE evaluation_id = :evaluationId
            """)
            .param("evaluationId", evaluationId)
            .query((rs, rowNum) ->
                new ExistingAlert(
                    rs.getObject("id", UUID.class),
                    rs.getString("severity_code")
                )
            )
            .optional()
            .orElseThrow(() ->
                new IllegalStateException(
                    "Conflicting alert could not be found"
                )
            );

        if (!approved.severityCode()
                .equals(existing.severityCode())) {
            throw new IllegalStateException(
                "Existing alert severity conflicts " +
                "with approved evaluation"
            );
        }

        return Optional.of(
            new AlertCreationResult(
                existing.id(),
                evaluationId,
                existing.severityCode(),
                false
            )
        );
    }
}
