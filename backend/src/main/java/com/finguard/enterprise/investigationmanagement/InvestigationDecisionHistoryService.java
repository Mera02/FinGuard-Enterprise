
package com.finguard.enterprise.investigationmanagement;

import java.time.Instant;
import java.time.OffsetDateTime;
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
public class InvestigationDecisionHistoryService {

    private final JdbcClient jdbcClient;

    public InvestigationDecisionHistoryService(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record DecisionHistoryEntry(
        UUID decisionId,
        UUID investigationId,
        UUID actorUserId,
        String decisionType,
        Instant occurredAt,
        String details
    ) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class InvestigationNotFoundException
            extends RuntimeException {

        public InvestigationNotFoundException() {
            super("Investigation not found");
        }
    }

    private void requireSupervisor(
            Authentication authentication) {

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication required"
            );
        }

        boolean sessionIsSupervisor =
            authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                    "ROLE_SUPERVISOR"
                        .equals(authority.getAuthority())
                );

        if (!sessionIsSupervisor) {
            throw new AccessDeniedException(
                "Decision history is Supervisor-only"
            );
        }

        String storedRole = jdbcClient.sql("""
            SELECT role_code
            FROM finguard.user_account
            WHERE login_identifier = :login
            OR id::text = :login
            """)
            .param("login", authentication.getName())
            .query(String.class)
            .optional()
            .orElseThrow(() ->
                new AccessDeniedException(
                    "Authenticated account not found"
                )
            );

        if (!"SUPERVISOR".equals(storedRole)) {
            throw new AccessDeniedException(
                "Decision history access denied"
            );
        }
    }

    @Transactional(readOnly = true)
    public List<DecisionHistoryEntry> findHistory(
            UUID investigationId,
            Authentication authentication) {

        requireSupervisor(authentication);

        if (investigationId == null) {
            throw new IllegalArgumentException(
                "Investigation ID is required"
            );
        }

        boolean exists = jdbcClient.sql("""
            SELECT EXISTS (
                SELECT 1
                FROM finguard.investigation
                WHERE id = :investigationId
            )
            """)
            .param("investigationId", investigationId)
            .query(Boolean.class)
            .single();

        if (!exists) {
            throw new InvestigationNotFoundException();
        }

        return jdbcClient.sql("""
            SELECT
                id,
                investigation_id,
                actor_user_id,
                decision_type,
                occurred_at,
                details
            FROM finguard.investigation_decision_entry
            WHERE investigation_id = :investigationId
            ORDER BY occurred_at ASC, id ASC
            """)
            .param("investigationId", investigationId)
            .query((rs, rowNum) ->
                new DecisionHistoryEntry(
                    rs.getObject("id", UUID.class),
                    rs.getObject(
                        "investigation_id", UUID.class
                    ),
                    rs.getObject(
                        "actor_user_id", UUID.class
                    ),
                    rs.getString("decision_type"),
                    rs.getObject(
                        "occurred_at",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getString("details")
                )
            )
            .list();
    }
}
