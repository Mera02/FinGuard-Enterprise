
package com.finguard.enterprise.investigationmanagement;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

@Service
public class InvestigationStatusService {

    private final JdbcClient jdbcClient;

    public InvestigationStatusService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record StatusResult(
        UUID investigationId,
        String previousStatus,
        String currentStatus
    ) {}

    private record Actor(UUID id, String roleCode) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class InvestigationNotFoundException
            extends RuntimeException {

        public InvestigationNotFoundException() {
            super("Investigation not found");
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class InvestigationConflictException
            extends RuntimeException {

        public InvestigationConflictException(String message) {
            super(message);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StatusResult changeStatus(
            UUID investigationId,
            String nextStatus,
            Authentication authentication) {

        if (investigationId == null) {
            throw new IllegalArgumentException(
                "Investigation ID is required"
            );
        }

        if (!"IN_PROGRESS".equals(nextStatus) &&
                !"CLOSED".equals(nextStatus)) {
            throw new IllegalArgumentException(
                "Unsupported target investigation status"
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

        boolean permittedRole =
            "FRAUD_ANALYST".equals(actor.roleCode()) ||
            "SUPERVISOR".equals(actor.roleCode());

        boolean matchingSessionRole =
            authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                    ("ROLE_" + actor.roleCode())
                        .equals(authority.getAuthority())
                );

        if (!permittedRole || !matchingSessionRole) {
            throw new AccessDeniedException(
                "Investigation management is not permitted"
            );
        }

        if ("CLOSED".equals(nextStatus) &&
                !"SUPERVISOR".equals(actor.roleCode())) {
            throw new AccessDeniedException(
                "Only Supervisor may close investigations"
            );
        }

        // Find the parent alert before acquiring locks.
        UUID alertId = jdbcClient.sql("""
            SELECT originating_alert_id
            FROM finguard.investigation
            WHERE id = :investigationId
            """)
            .param("investigationId", investigationId)
            .query(UUID.class)
            .optional()
            .orElseThrow(InvestigationNotFoundException::new);

        // Consistent ordering with alert management:
        // lock parent alert before investigation.
        jdbcClient.sql("""
            SELECT id
            FROM finguard.fraud_alert
            WHERE id = :alertId
            FOR UPDATE
            """)
            .param("alertId", alertId)
            .query(UUID.class)
            .single();

        // Prevent concurrent investigation transitions
        // and note creation from overlapping incorrectly.
        String currentStatus = jdbcClient.sql("""
            SELECT status_code
            FROM finguard.investigation
            WHERE id = :investigationId
            FOR UPDATE
            """)
            .param("investigationId", investigationId)
            .query(String.class)
            .optional()
            .orElseThrow(InvestigationNotFoundException::new);

        boolean permittedTransition =
            ("OPEN".equals(currentStatus) &&
                "IN_PROGRESS".equals(nextStatus)) ||
            ("IN_PROGRESS".equals(currentStatus) &&
                "CLOSED".equals(nextStatus));

        if (!permittedTransition) {
            throw new InvestigationConflictException(
                "Prohibited investigation status transition"
            );
        }

        int updated = jdbcClient.sql("""
            UPDATE finguard.investigation
            SET
                status_code = :nextStatus,
                updated_at = CURRENT_TIMESTAMP
            WHERE id = :investigationId
              AND status_code = :currentStatus
            """)
            .param("nextStatus", nextStatus)
            .param("investigationId", investigationId)
            .param("currentStatus", currentStatus)
            .update();

        if (updated != 1) {
            throw new InvestigationConflictException(
                "Investigation status changed concurrently"
            );
        }

        String eventType =
            "INVESTIGATION_STATUS_" +
            currentStatus + "_TO_" + nextStatus;

        // Mandatory investigation decision history.
        jdbcClient.sql("""
            INSERT INTO finguard.investigation_decision_entry (
                investigation_id,
                actor_user_id,
                decision_type,
                occurred_at,
                details
            )
            VALUES (
                :investigationId,
                :actorId,
                :decisionType,
                CURRENT_TIMESTAMP,
                :details
            )
            """)
            .param("investigationId", investigationId)
            .param("actorId", actor.id())
            .param("decisionType", eventType)
            .param(
                "details",
                currentStatus + " -> " + nextStatus
            )
            .update();

        // General audit is separate from decision history.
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
                'INVESTIGATION',
                :resourceId,
                'SUCCESS'
            )
            """)
            .param("actorId", actor.id())
            .param("eventType", eventType)
            .param(
                "resourceId",
                investigationId.toString()
            )
            .update();

        return new StatusResult(
            investigationId,
            currentStatus,
            nextStatus
        );
    }
}
