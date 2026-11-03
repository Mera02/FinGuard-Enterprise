
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.alertmanagement.FraudAlertReadService;
import com.finguard.enterprise.alertmanagement.FraudAlertReadService.AlertDetails;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvestigationReadService {

    private final JdbcClient jdbcClient;
    private final FraudAlertReadService alertReadService;

    public InvestigationReadService(
            JdbcClient jdbcClient,
            FraudAlertReadService alertReadService) {
        this.jdbcClient = jdbcClient;
        this.alertReadService = alertReadService;
    }

    public record InvestigationSummary(
            UUID investigationId,
            UUID originatingAlertId,
            String statusCode,
            Instant createdAt,
            Instant updatedAt,
            String alertStatusCode,
            String alertSeverityCode,
            BigDecimal riskScore,
            String riskCategoryCode) {
    }

    public record InvestigationDetails(
            UUID investigationId,
            UUID originatingAlertId,
            String statusCode,
            Instant createdAt,
            Instant updatedAt,
            AlertDetails alert) {
    }

    private record InvestigationRow(
            UUID id,
            UUID alertId,
            String status,
            Instant createdAt,
            Instant updatedAt) {
    }

    private static Instant readInstant(
            ResultSet rs,
            String column) throws SQLException {

        OffsetDateTime value =
            rs.getObject(column, OffsetDateTime.class);

        return value == null ? null : value.toInstant();
    }

    private void requireReader(Authentication authentication) {

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication required"
            );
        }

        System.out.println(
            "TASK046 LOGIN = [" + authentication.getName() + "]"
        );

        System.out.println(
            "TASK046 DATABASE = " +
            jdbcClient.sql("""
                SELECT current_database() || ':' || inet_server_port()
                """)
                .query(String.class)
                .single()
        );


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

        boolean permitted =
            "FRAUD_ANALYST".equals(storedRole) ||
            "SUPERVISOR".equals(storedRole);

        boolean matchesSession =
            authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                    ("ROLE_" + storedRole)
                        .equals(authority.getAuthority())
                );

        if (!permitted || !matchesSession) {
            throw new AccessDeniedException(
                "Investigation review is not permitted"
            );
        }
    }

    @Transactional(readOnly = true)
    public List<InvestigationSummary> findRecent(
            Authentication authentication) {

        requireReader(authentication);

        return jdbcClient.sql("""
            SELECT
                i.id AS investigation_id,
                i.originating_alert_id,
                i.status_code,
                i.created_at,
                i.updated_at,
                a.status_code AS alert_status,
                a.severity_code AS alert_severity,
                fe.risk_score,
                fe.risk_category_code
            FROM finguard.investigation i
            JOIN finguard.fraud_alert a
              ON a.id = i.originating_alert_id
            JOIN finguard.fraud_evaluation fe
              ON fe.id = a.evaluation_id
            ORDER BY i.created_at DESC, i.id DESC
            LIMIT 100
            """)
            .query((rs, rowNum) ->
                new InvestigationSummary(
                    rs.getObject(
                        "investigation_id", UUID.class
                    ),
                    rs.getObject(
                        "originating_alert_id", UUID.class
                    ),
                    rs.getString("status_code"),
                    readInstant(rs, "created_at"),
                    readInstant(rs, "updated_at"),
                    rs.getString("alert_status"),
                    rs.getString("alert_severity"),
                    rs.getBigDecimal("risk_score"),
                    rs.getString("risk_category_code")
                )
            )
            .list();
    }

    @Transactional(readOnly = true)
    public Optional<InvestigationDetails> findById(
            UUID investigationId,
            Authentication authentication) {

        requireReader(authentication);

        if (investigationId == null) {
            throw new IllegalArgumentException(
                "Investigation ID is required"
            );
        }

        Optional<InvestigationRow> row = jdbcClient.sql("""
            SELECT
                id,
                originating_alert_id,
                status_code,
                created_at,
                updated_at
            FROM finguard.investigation
            WHERE id = :investigationId
            """)
            .param("investigationId", investigationId)
            .query((rs, rowNum) ->
                new InvestigationRow(
                    rs.getObject("id", UUID.class),
                    rs.getObject(
                        "originating_alert_id", UUID.class
                    ),
                    rs.getString("status_code"),
                    readInstant(rs, "created_at"),
                    readInstant(rs, "updated_at")
                )
            )
            .optional();

        return row.map(investigation -> {

            AlertDetails alert = alertReadService
                .findById(investigation.alertId())
                .orElseThrow(() ->
                    new IllegalStateException(
                        "Linked fraud alert is missing"
                    )
                );

            return new InvestigationDetails(
                investigation.id(),
                investigation.alertId(),
                investigation.status(),
                investigation.createdAt(),
                investigation.updatedAt(),
                alert
            );
        });
    }
}
