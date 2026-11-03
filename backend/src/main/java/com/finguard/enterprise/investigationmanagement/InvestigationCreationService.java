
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
public class InvestigationCreationService {

    private final JdbcClient jdbcClient;

    public InvestigationCreationService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record CreatedInvestigation(
        UUID investigationId,
        UUID alertId,
        String statusCode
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
    public static class InvestigationConflictException
            extends RuntimeException {

        public InvestigationConflictException(String message) {
            super(message);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreatedInvestigation create(
            UUID alertId,
            Authentication authentication) {

        if (alertId == null) {
            throw new IllegalArgumentException(
                "Alert ID is required"
            );
        }

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                authentication.getAuthorities().stream()
                    .noneMatch(a ->
                        "ROLE_FRAUD_ANALYST"
                            .equals(a.getAuthority()))) {

            throw new AccessDeniedException(
                "Only Fraud Analyst may open investigations"
            );
        }

        // Verify the account and its persisted role.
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

        if (!"FRAUD_ANALYST".equals(actor.roleCode())) {
            throw new AccessDeniedException(
                "Investigation creation is not permitted"
            );
        }

        // Use the same alert-row lock as alert closure.
        String alertStatus = jdbcClient.sql("""
            SELECT status_code
            FROM finguard.fraud_alert
            WHERE id = :alertId
            FOR UPDATE
            """)
            .param("alertId", alertId)
            .query(String.class)
            .optional()
            .orElseThrow(AlertNotFoundException::new);

        if (!"IN_REVIEW".equals(alertStatus)) {
            throw new InvestigationConflictException(
                "Only IN_REVIEW alerts support investigation creation"
            );
        }

        // UNIQUE constraint is the final concurrency guard.
        UUID investigationId = jdbcClient.sql("""
            INSERT INTO finguard.investigation (
                originating_alert_id,
                status_code
            )
            VALUES (
                :alertId,
                'OPEN'
            )
            ON CONFLICT (originating_alert_id)
            DO NOTHING
            RETURNING id
            """)
            .param("alertId", alertId)
            .query(UUID.class)
            .optional()
            .orElseThrow(() ->
                new InvestigationConflictException(
                    "An investigation already exists for this alert"
                )
            );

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
                'INVESTIGATION_OPENED',
                CURRENT_TIMESTAMP,
                'Opened from an IN_REVIEW fraud alert'
            )
            """)
            .param("investigationId", investigationId)
            .param("actorId", actor.id())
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
                'INVESTIGATION_OPENED',
                CURRENT_TIMESTAMP,
                'INVESTIGATION',
                :resourceId,
                'SUCCESS'
            )
            """)
            .param("actorId", actor.id())
            .param("resourceId", investigationId.toString())
            .update();

        return new CreatedInvestigation(
            investigationId,
            alertId,
            "OPEN"
        );
    }
}
