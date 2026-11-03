
package com.finguard.enterprise.auditlogging;

import com.finguard.enterprise.useradministration.UserAdministrationAccessGuard;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditHistoryService {

    private final JdbcClient jdbcClient;
    private final UserAdministrationAccessGuard accessGuard;

    public AuditHistoryService(
            JdbcClient jdbcClient,
            UserAdministrationAccessGuard accessGuard) {

        this.jdbcClient = jdbcClient;
        this.accessGuard = accessGuard;
    }

    public record AuditEventView(
            UUID eventId,
            UUID actorUserId,
            String eventType,
            Instant occurredAt,
            String resourceType,
            String resourceIdentifier,
            String outcomeCode) {
    }

    private String normalizeFilter(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized =
            value.trim().toUpperCase(Locale.ROOT);

        if (!normalized.matches("[A-Z][A-Z0-9_]{0,79}")) {
            throw new IllegalArgumentException(
                "Invalid audit history filter"
            );
        }

        return normalized;
    }

    @Transactional(readOnly = true)
    public List<AuditEventView> findHistory(
            String eventType,
            String outcomeCode,
            Authentication authentication) {

        // Verify both session and stored Administrator role.
        accessGuard.requireAdministrator(authentication);

        String validatedEventType =
            normalizeFilter(eventType);

        String validatedOutcome =
            normalizeFilter(outcomeCode);

        // Only constant SQL fragments are appended.
        // User-supplied filters remain bound parameters.
        StringBuilder sql = new StringBuilder("""
            SELECT
                id,
                actor_user_id,
                event_type,
                occurred_at,
                resource_type,
                resource_identifier,
                outcome_code
            FROM finguard.audit_event
            WHERE 1 = 1
            """);

        if (validatedEventType != null) {
            sql.append("""
                AND event_type = :eventType
                """);
        }

        if (validatedOutcome != null) {
            sql.append("""
                AND outcome_code = :outcomeCode
                """);
        }

        sql.append("""
            ORDER BY occurred_at DESC, id DESC
            LIMIT 100
            """);

        JdbcClient.StatementSpec statement =
            jdbcClient.sql(sql.toString());

        if (validatedEventType != null) {
            statement = statement.param(
                "eventType",
                validatedEventType
            );
        }

        if (validatedOutcome != null) {
            statement = statement.param(
                "outcomeCode",
                validatedOutcome
            );
        }

        return statement
            .query((rs, rowNum) ->
                new AuditEventView(
                    rs.getObject("id", UUID.class),
                    rs.getObject(
                        "actor_user_id", UUID.class
                    ),
                    rs.getString("event_type"),
                    rs.getObject(
                        "occurred_at",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getString("resource_type"),
                    rs.getString("resource_identifier"),
                    rs.getString("outcome_code")
                )
            )
            .list();
    }
}
