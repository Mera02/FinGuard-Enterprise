
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.alertmanagement
    .FraudAlertReadService.AlertSummary;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

@Service
public class FraudAlertManagementService {

    private final JdbcClient jdbcClient;

    public FraudAlertManagementService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record StatusResult(
        UUID alertId,
        String previousStatus,
        String currentStatus
    ) {}

    private record Actor(UUID id, String roleCode) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class AlertNotFoundException
            extends RuntimeException {

        public AlertNotFoundException() {
            super("Fraud alert not found");
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class AlertConflictException
            extends RuntimeException {

        public AlertConflictException(String message) {
            super(message);
        }
    }

    @Transactional(readOnly = true)
    public List<AlertSummary> findFiltered(
            String status,
            String severity) {

        if (status != null &&
                !List.of("NEW", "IN_REVIEW", "CLOSED")
                    .contains(status)) {
            throw new IllegalArgumentException(
                "Invalid alert status filter"
            );
        }

        if (severity != null &&
                !List.of("ELEVATED", "CRITICAL")
                    .contains(severity)) {
            throw new IllegalArgumentException(
                "Invalid alert severity filter"
            );
        }

        StringBuilder sql = new StringBuilder("""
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
            WHERE 1 = 1
            """);

        if (status != null) {
            sql.append(" AND a.status_code = :status\n");
        }

        if (severity != null) {
            sql.append(" AND a.severity_code = :severity\n");
        }

        sql.append("""
            ORDER BY a.created_at DESC, a.id DESC
            LIMIT 100
            """);

        JdbcClient.StatementSpec query =
            jdbcClient.sql(sql.toString());

        if (status != null) {
            query = query.param("status", status);
        }

        if (severity != null) {
            query = query.param("severity", severity);
        }

        return query.query((rs, rowNum) ->
            new AlertSummary(
                rs.getObject("alert_id", UUID.class),
                rs.getObject("evaluation_id", UUID.class),
                rs.getObject("transaction_id", UUID.class),
                rs.getString("status_code"),
                rs.getString("severity_code"),
                rs.getObject(
                    "created_at",
                    java.time.OffsetDateTime.class
                ).toInstant(),
                rs.getBigDecimal("risk_score"),
                rs.getString("risk_category_code")
            )
        ).list();
    }

    @Transactional
    public StatusResult changeStatus(
            UUID alertId,
            String nextStatus,
            Authentication authentication) {

        if (alertId == null) {
            throw new IllegalArgumentException(
                "Alert ID is required"
            );
        }

        if (!"IN_REVIEW".equals(nextStatus) &&
                !"CLOSED".equals(nextStatus)) {
            throw new IllegalArgumentException(
                "Unsupported target alert status"
            );
        }

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication is required"
            );
        }

        Actor actor = jdbcClient.sql("""
            SELECT id, role_code
            FROM finguard.user_account
            WHERE login_identifier = :login
            OR id::text = :login
            """)
            .param("login", authentication.getName())
            .query((rs, rowNum) ->
                new Actor(
                    rs.getObject("id", UUID.class),
                    rs.getString("role_code")
                )
            )
            .optional()
            .orElseThrow(() ->
                new AccessDeniedException(
                    "Authenticated account not found"
                )
            );

        boolean allowedRole =
            "FRAUD_ANALYST".equals(actor.roleCode()) ||
            "SUPERVISOR".equals(actor.roleCode());

        boolean matchingSessionRole =
            authentication.getAuthorities().stream()
                .anyMatch(authority ->
                    ("ROLE_" + actor.roleCode())
                        .equals(authority.getAuthority())
                );

        if (!allowedRole || !matchingSessionRole) {
            throw new AccessDeniedException(
                "Alert management is not permitted"
            );
        }

        if ("CLOSED".equals(nextStatus) &&
                !"SUPERVISOR".equals(actor.roleCode())) {
            throw new AccessDeniedException(
                "Only Supervisor may close an alert"
            );
        }

        // Lock the alert for the entire status change.
        String currentStatus = jdbcClient.sql("""
            SELECT status_code
            FROM finguard.fraud_alert
            WHERE id = :alertId
            FOR UPDATE
            """)
            .param("alertId", alertId)
            .query(String.class)
            .optional()
            .orElseThrow(AlertNotFoundException::new);

        boolean permittedTransition =
            ("NEW".equals(currentStatus) &&
                "IN_REVIEW".equals(nextStatus)) ||
            ("IN_REVIEW".equals(currentStatus) &&
                "CLOSED".equals(nextStatus));

        if (!permittedTransition) {
            throw new AlertConflictException(
                "Prohibited alert status transition"
            );
        }

        if ("CLOSED".equals(nextStatus)) {

            boolean activeInvestigation = jdbcClient.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM finguard.investigation
                    WHERE originating_alert_id = :alertId
                      AND status_code IN (
                          'OPEN',
                          'IN_PROGRESS'
                      )
                )
                """)
                .param("alertId", alertId)
                .query(Boolean.class)
                .single();

            if (activeInvestigation) {
                throw new AlertConflictException(
                    "Alert has an active investigation"
                );
            }
        }

        int updated = jdbcClient.sql("""
            UPDATE finguard.fraud_alert
            SET status_code = :status
            WHERE id = :alertId
              AND status_code = :previousStatus
            """)
            .param("status", nextStatus)
            .param("alertId", alertId)
            .param("previousStatus", currentStatus)
            .update();

        if (updated != 1) {
            throw new AlertConflictException(
                "Alert status changed concurrently"
            );
        }

        // Same transaction: audit failure rolls back
        // the successful status update.
        jdbcClient.sql("""
            INSERT INTO finguard.audit_event (
                actor_user_id,
                event_type,
                occurred_at,
                resource_type,
                resource_identifier,
                outcome_code
            )
            VALUES (
                :actorId,
                :eventType,
                CURRENT_TIMESTAMP,
                'FRAUD_ALERT',
                :resourceId,
                'SUCCESS'
            )
            """)
            .param("actorId", actor.id())
            .param(
                "eventType",
                "ALERT_STATUS_" + currentStatus +
                    "_TO_" + nextStatus
            )
            .param("resourceId", alertId.toString())
            .update();

        return new StatusResult(
            alertId,
            currentStatus,
            nextStatus
        );
    }
}
