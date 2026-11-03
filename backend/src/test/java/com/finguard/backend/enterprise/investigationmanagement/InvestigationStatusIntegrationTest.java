
package com.finguard.enterprise.investigationmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.investigationmanagement
    .InvestigationStatusService.*;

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
class InvestigationStatusIntegrationTest {

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    InvestigationStatusService service;

    private record Actor(
        UUID id,
        Authentication authentication
    ) {}

    private Actor actor(String role) {
        UUID id = UUID.randomUUID();
        String login = "task044-" + id;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code
            )
            VALUES (:id, :login, 'test-verifier', :role)
            """)
            .param("id", id)
            .param("login", login)
            .param("role", role)
            .update();

        return new Actor(
            id,
            new UsernamePasswordAuthenticationToken(
                login,
                "unused",
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_" + role
                    )
                )
            )
        );
    }

    private UUID investigation(String initialStatus) {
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
                :id, :source, 'TASK044-DEST',
                12000.0000, 'BAM', :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "TASK044-" + transactionId)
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
                50.0000,
                'MEDIUM',
                'TASK-044 status test'
            )
            RETURNING id
            """)
            .param("transactionId", transactionId)
            .query(UUID.class)
            .single();

        UUID alertId = jdbcClient.sql("""
            INSERT INTO finguard.fraud_alert (
                evaluation_id,
                status_code,
                severity_code
            )
            VALUES (
                :evaluationId,
                'IN_REVIEW',
                'ELEVATED'
            )
            RETURNING id
            """)
            .param("evaluationId", evaluationId)
            .query(UUID.class)
            .single();

        return jdbcClient.sql("""
            INSERT INTO finguard.investigation (
                originating_alert_id,
                status_code
            )
            VALUES (:alertId, :status)
            RETURNING id
            """)
            .param("alertId", alertId)
            .param("status", initialStatus)
            .query(UUID.class)
            .single();
    }

    private String status(UUID id) {
        return jdbcClient.sql("""
            SELECT status_code
            FROM finguard.investigation
            WHERE id = :id
            """)
            .param("id", id)
            .query(String.class)
            .single();
    }

    private long historyCount(UUID id) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.investigation_decision_entry
            WHERE investigation_id = :id
              AND decision_type LIKE 'INVESTIGATION_STATUS_%'
            """)
            .param("id", id)
            .query(Long.class)
            .single();
    }

    private long auditCount(UUID id) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE resource_type = 'INVESTIGATION'
              AND resource_identifier = :id
              AND event_type LIKE 'INVESTIGATION_STATUS_%'
              AND outcome_code = 'SUCCESS'
            """)
            .param("id", id.toString())
            .query(Long.class)
            .single();
    }

    @Test
    void analystCanStartInvestigationProgress() {
        UUID id = investigation("OPEN");
        Actor analyst = actor("FRAUD_ANALYST");

        StatusResult result = service.changeStatus(
            id, "IN_PROGRESS", analyst.authentication()
        );

        assertEquals("OPEN", result.previousStatus());
        assertEquals("IN_PROGRESS", result.currentStatus());
        assertEquals("IN_PROGRESS", status(id));
        assertEquals(1L, historyCount(id));
        assertEquals(1L, auditCount(id));

        UUID historyActor = jdbcClient.sql("""
            SELECT actor_user_id
            FROM finguard.investigation_decision_entry
            WHERE investigation_id = :id
            """)
            .param("id", id)
            .query(UUID.class)
            .single();

        assertEquals(analyst.id(), historyActor);
    }

    @Test
    void supervisorCanStartInvestigationProgress() {
        UUID id = investigation("OPEN");
        Actor supervisor = actor("SUPERVISOR");

        service.changeStatus(
            id, "IN_PROGRESS", supervisor.authentication()
        );

        assertEquals("IN_PROGRESS", status(id));
        assertEquals(1L, historyCount(id));
    }

    @Test
    void supervisorCanCloseInProgressInvestigation() {
        UUID id = investigation("IN_PROGRESS");
        Actor supervisor = actor("SUPERVISOR");

        StatusResult result = service.changeStatus(
            id, "CLOSED", supervisor.authentication()
        );

        assertEquals("IN_PROGRESS", result.previousStatus());
        assertEquals("CLOSED", result.currentStatus());
        assertEquals("CLOSED", status(id));
        assertEquals(1L, historyCount(id));
        assertEquals(1L, auditCount(id));

        String alertStatus = jdbcClient.sql("""
            SELECT a.status_code
            FROM finguard.fraud_alert a
            JOIN finguard.investigation i
              ON i.originating_alert_id = a.id
            WHERE i.id = :id
            """)
            .param("id", id)
            .query(String.class)
            .single();

        assertEquals("IN_REVIEW", alertStatus);
    }

    @Test
    void analystCannotCloseInvestigation() {
        UUID id = investigation("IN_PROGRESS");
        Actor analyst = actor("FRAUD_ANALYST");

        assertThrows(
            AccessDeniedException.class,
            () -> service.changeStatus(
                id, "CLOSED", analyst.authentication()
            )
        );

        assertEquals("IN_PROGRESS", status(id));
        assertEquals(0L, historyCount(id));
        assertEquals(0L, auditCount(id));
    }

    @Test
    void cannotSkipDirectlyFromOpenToClosed() {
        UUID id = investigation("OPEN");
        Actor supervisor = actor("SUPERVISOR");

        assertThrows(
            InvestigationConflictException.class,
            () -> service.changeStatus(
                id, "CLOSED", supervisor.authentication()
            )
        );

        assertEquals("OPEN", status(id));
        assertEquals(0L, historyCount(id));
        assertEquals(0L, auditCount(id));
    }

    @Test
    void closedInvestigationCannotBeReopened() {
        UUID id = investigation("CLOSED");
        Actor supervisor = actor("SUPERVISOR");

        assertThrows(
            InvestigationConflictException.class,
            () -> service.changeStatus(
                id, "IN_PROGRESS",
                supervisor.authentication()
            )
        );

        assertEquals("CLOSED", status(id));
        assertEquals(0L, historyCount(id));
    }

    @Test
    void repeatedTransitionIsRejected() {
        UUID id = investigation("IN_PROGRESS");
        Actor analyst = actor("FRAUD_ANALYST");

        assertThrows(
            InvestigationConflictException.class,
            () -> service.changeStatus(
                id, "IN_PROGRESS", analyst.authentication()
            )
        );

        assertEquals(0L, historyCount(id));
        assertEquals(0L, auditCount(id));
    }

    @Test
    void invalidTargetStatusIsRejected() {
        UUID id = investigation("OPEN");
        Actor supervisor = actor("SUPERVISOR");

        assertThrows(
            IllegalArgumentException.class,
            () -> service.changeStatus(
                id, "INVALID", supervisor.authentication()
            )
        );

        assertEquals("OPEN", status(id));
    }

    @Test
    void unknownInvestigationIsRejected() {
        Actor analyst = actor("FRAUD_ANALYST");

        assertThrows(
            InvestigationNotFoundException.class,
            () -> service.changeStatus(
                UUID.randomUUID(),
                "IN_PROGRESS",
                analyst.authentication()
            )
        );
    }

    @Test
    void administratorCannotChangeInvestigation() {
        UUID id = investigation("OPEN");
        Actor administrator = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> service.changeStatus(
                id, "IN_PROGRESS",
                administrator.authentication()
            )
        );

        assertEquals("OPEN", status(id));
        assertEquals(0L, historyCount(id));
    }

    @Test
    void forgedSessionRoleIsRejected() {
        UUID id = investigation("OPEN");
        Actor admin = actor("ADMINISTRATOR");

        Authentication forged =
            new UsernamePasswordAuthenticationToken(
                admin.authentication().getName(),
                "unused",
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_FRAUD_ANALYST"
                    )
                )
            );

        assertThrows(
            AccessDeniedException.class,
            () -> service.changeStatus(
                id, "IN_PROGRESS", forged
            )
        );

        assertEquals("OPEN", status(id));
    }
}
