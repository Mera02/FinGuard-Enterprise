
package com.finguard.enterprise.alertmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement
    .FraudAlertManagementService.AlertConflictException;
import com.finguard.enterprise.alertmanagement
    .FraudAlertManagementService.AlertNotFoundException;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication
    .UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority
    .SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class FraudAlertManagementIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private FraudAlertManagementService service;

    private record TestActor(
        UUID userId,
        Authentication authentication
    ) {}

    private TestActor actor(String role) {
        UUID id = UUID.randomUUID();
        String login = "task039-" + id;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code
            )
            VALUES (
                :id,
                :login,
                'test-password-verifier',
                :role
            )
            """)
            .param("id", id)
            .param("login", login)
            .param("role", role)
            .update();

        Authentication authentication =
            new UsernamePasswordAuthenticationToken(
                login,
                "unused",
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_" + role
                    )
                )
            );

        return new TestActor(id, authentication);
    }

    private UUID createAlert(String severity) {
        UUID transactionId = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            )
            VALUES (
                :id,
                'TASK039-SOURCE',
                'TASK039-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", transactionId)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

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
                CURRENT_TIMESTAMP,
                :score,
                'HIGH',
                'TASK-039 fixture'
            )
            RETURNING id
            """)
            .param("transactionId", transactionId)
            .param(
                "score",
                "CRITICAL".equals(severity)
                    ? new java.math.BigDecimal("80.0000")
                    : new java.math.BigDecimal("70.0000")
            )
            .query(UUID.class)
            .single();

        return jdbcClient.sql("""
            INSERT INTO finguard.fraud_alert (
                evaluation_id,
                status_code,
                severity_code
            )
            VALUES (
                :evaluationId,
                'NEW',
                :severity
            )
            RETURNING id
            """)
            .param("evaluationId", evaluationId)
            .param("severity", severity)
            .query(UUID.class)
            .single();
    }

    private String status(UUID alertId) {
        return jdbcClient.sql("""
            SELECT status_code
            FROM finguard.fraud_alert
            WHERE id = :id
            """)
            .param("id", alertId)
            .query(String.class)
            .single();
    }

    private long auditCount(UUID alertId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE resource_type = 'FRAUD_ALERT'
              AND resource_identifier = :id
              AND outcome_code = 'SUCCESS'
            """)
            .param("id", alertId.toString())
            .query(Long.class)
            .single();
    }

    @Test
    void filterByStatusAndSeverity() {
        UUID elevated = createAlert("ELEVATED");
        UUID critical = createAlert("CRITICAL");

        var result = service.findFiltered(
            "NEW", "CRITICAL"
        );

        assertTrue(result.stream()
            .anyMatch(a -> a.alertId().equals(critical)));

        assertFalse(result.stream()
            .anyMatch(a -> a.alertId().equals(elevated)));
    }

    @Test
    void invalidFiltersAreRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.findFiltered("INVALID", null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.findFiltered(null, "UNKNOWN")
        );
    }

    @Test
    void analystCanMoveNewToInReview() {
        UUID id = createAlert("ELEVATED");
        TestActor analyst = actor("FRAUD_ANALYST");

        var result = service.changeStatus(
            id,
            "IN_REVIEW",
            analyst.authentication()
        );

        assertEquals("NEW", result.previousStatus());
        assertEquals("IN_REVIEW", status(id));
        assertEquals(1L, auditCount(id));

        UUID auditedActor = jdbcClient.sql("""
            SELECT actor_user_id
            FROM finguard.audit_event
            WHERE resource_identifier = :id
              AND event_type =
                  'ALERT_STATUS_NEW_TO_IN_REVIEW'
            """)
            .param("id", id.toString())
            .query(UUID.class)
            .single();

        assertEquals(analyst.userId(), auditedActor);
    }

    @Test
    void supervisorCanCloseReviewedAlert() {
        UUID id = createAlert("CRITICAL");
        TestActor supervisor = actor("SUPERVISOR");

        service.changeStatus(
            id, "IN_REVIEW",
            supervisor.authentication()
        );

        service.changeStatus(
            id, "CLOSED",
            supervisor.authentication()
        );

        assertEquals("CLOSED", status(id));
        assertEquals(2L, auditCount(id));
    }

    @Test
    void analystCannotCloseAlert() {
        UUID id = createAlert("ELEVATED");

        var analyst = actor("FRAUD_ANALYST");

        service.changeStatus(
            id, "IN_REVIEW",
            analyst.authentication()
        );

        assertThrows(
            AccessDeniedException.class,
            () -> service.changeStatus(
                id, "CLOSED",
                analyst.authentication()
            )
        );

        assertEquals("IN_REVIEW", status(id));
        assertEquals(1L, auditCount(id));
    }

    @Test
    void activeInvestigationPreventsClosure() {
        UUID id = createAlert("CRITICAL");
        var supervisor = actor("SUPERVISOR");

        service.changeStatus(
            id, "IN_REVIEW",
            supervisor.authentication()
        );

        jdbcClient.sql("""
            INSERT INTO finguard.investigation (
                originating_alert_id,
                status_code
            )
            VALUES (
                :id,
                'OPEN'
            )
            """)
            .param("id", id)
            .update();

        assertThrows(
            AlertConflictException.class,
            () -> service.changeStatus(
                id, "CLOSED",
                supervisor.authentication()
            )
        );

        assertEquals("IN_REVIEW", status(id));
        assertEquals(1L, auditCount(id));
    }

    @Test
    void closedAlertCannotBeReopened() {
        UUID id = createAlert("ELEVATED");
        var supervisor = actor("SUPERVISOR");

        service.changeStatus(
            id, "IN_REVIEW",
            supervisor.authentication()
        );

        service.changeStatus(
            id, "CLOSED",
            supervisor.authentication()
        );

        assertThrows(
            AlertConflictException.class,
            () -> service.changeStatus(
                id, "IN_REVIEW",
                supervisor.authentication()
            )
        );

        assertEquals("CLOSED", status(id));
        assertEquals(2L, auditCount(id));
    }

    @Test
    void administratorCannotChangeAlertStatus() {
        UUID id = createAlert("ELEVATED");
        var admin = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> service.changeStatus(
                id, "IN_REVIEW",
                admin.authentication()
            )
        );

        assertEquals("NEW", status(id));
        assertEquals(0L, auditCount(id));
    }

    @Test
    void nonexistentAlertIsRejected() {
        var supervisor = actor("SUPERVISOR");

        assertThrows(
            AlertNotFoundException.class,
            () -> service.changeStatus(
                UUID.randomUUID(),
                "IN_REVIEW",
                supervisor.authentication()
            )
        );
    }
}
