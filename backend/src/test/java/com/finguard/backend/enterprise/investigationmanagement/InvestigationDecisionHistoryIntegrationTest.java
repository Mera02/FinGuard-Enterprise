
package com.finguard.enterprise.investigationmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.investigationmanagement
    .InvestigationDecisionHistoryService.InvestigationNotFoundException;
import com.finguard.enterprise.investigationmanagement
    .InvestigationStatusService.InvestigationConflictException;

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
class InvestigationDecisionHistoryIntegrationTest {

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    InvestigationCreationService creationService;

    @Autowired
    InvestigationStatusService statusService;

    @Autowired
    InvestigationDecisionHistoryService historyService;

    private record Actor(
        UUID id,
        Authentication authentication
    ) {}

    private record Fixture(
        UUID investigationId,
        Actor analyst,
        Actor supervisor
    ) {}

    private Actor actor(String role) {
        UUID id = UUID.randomUUID();
        String login = "task045-" + id;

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

    private Fixture fixture() {
        Actor analyst = actor("FRAUD_ANALYST");
        Actor supervisor = actor("SUPERVISOR");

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
                :source,
                'TASK045-DEST',
                12000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "TASK045-" + transactionId)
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
                'TASK-045 test evaluation'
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

        UUID investigationId = creationService.create(
            alertId,
            analyst.authentication()
        ).investigationId();

        return new Fixture(
            investigationId,
            analyst,
            supervisor
        );
    }

    private long auditCount(UUID investigationId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE resource_type = 'INVESTIGATION'
              AND resource_identifier = :id
              AND outcome_code = 'SUCCESS'
            """)
            .param("id", investigationId.toString())
            .query(Long.class)
            .single();
    }

    private long historyCount(UUID investigationId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.investigation_decision_entry
            WHERE investigation_id = :id
            """)
            .param("id", investigationId)
            .query(Long.class)
            .single();
    }

    @Test
    void supervisorSeesOpeningAndTransitionsWithAudit() {
        Fixture f = fixture();

        statusService.changeStatus(
            f.investigationId(),
            "IN_PROGRESS",
            f.analyst().authentication()
        );

        statusService.changeStatus(
            f.investigationId(),
            "CLOSED",
            f.supervisor().authentication()
        );

        var entries = historyService.findHistory(
            f.investigationId(),
            f.supervisor().authentication()
        );

        
            assertEquals(3, entries.size());

            var decisionTypes = entries.stream()
                .map(entry -> entry.decisionType())
                .toList();

            assertTrue(decisionTypes.containsAll(List.of(
                "INVESTIGATION_OPENED",
                "INVESTIGATION_STATUS_OPEN_TO_IN_PROGRESS",
                "INVESTIGATION_STATUS_IN_PROGRESS_TO_CLOSED"
            )));

            assertEquals(
                f.analyst().id(),
                entries.stream()
                    .filter(entry ->
                        "INVESTIGATION_OPENED"
                            .equals(entry.decisionType()))
                    .findFirst()
                    .orElseThrow()
                    .actorUserId()
            );

            assertEquals(
                f.supervisor().id(),
                entries.stream()
                    .filter(entry ->
                        "INVESTIGATION_STATUS_IN_PROGRESS_TO_CLOSED"
                            .equals(entry.decisionType()))
                    .findFirst()
                    .orElseThrow()
                    .actorUserId()
            );

    }

    @Test
    void rejectedTransitionCreatesNoSuccessRecords() {
        Fixture f = fixture();

        assertThrows(
            InvestigationConflictException.class,
            () -> statusService.changeStatus(
                f.investigationId(),
                "CLOSED",
                f.supervisor().authentication()
            )
        );

        assertEquals(1L, historyCount(f.investigationId()));
        assertEquals(1L, auditCount(f.investigationId()));
    }

    @Test
    void fraudAnalystCannotReadDecisionHistory() {
        Fixture f = fixture();

        assertThrows(
            AccessDeniedException.class,
            () -> historyService.findHistory(
                f.investigationId(),
                f.analyst().authentication()
            )
        );
    }

    @Test
    void administratorCannotReadDecisionHistory() {
        Fixture f = fixture();
        Actor administrator = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> historyService.findHistory(
                f.investigationId(),
                administrator.authentication()
            )
        );
    }

    @Test
    void forgedSupervisorRoleIsRejected() {
        Fixture f = fixture();
        Actor administrator = actor("ADMINISTRATOR");

        Authentication forged =
            new UsernamePasswordAuthenticationToken(
                administrator.authentication().getName(),
                "unused",
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_SUPERVISOR"
                    )
                )
            );

        assertThrows(
            AccessDeniedException.class,
            () -> historyService.findHistory(
                f.investigationId(),
                forged
            )
        );
    }

    @Test
    void nonexistentInvestigationReturnsNotFound() {
        Actor supervisor = actor("SUPERVISOR");

        assertThrows(
            InvestigationNotFoundException.class,
            () -> historyService.findHistory(
                UUID.randomUUID(),
                supervisor.authentication()
            )
        );
    }

    @Test
    void nullInvestigationIdIsRejected() {
        Actor supervisor = actor("SUPERVISOR");

        assertThrows(
            IllegalArgumentException.class,
            () -> historyService.findHistory(
                null,
                supervisor.authentication()
            )
        );
    }

    @Test
    void historyIsScopedToRequestedInvestigation() {
        Fixture first = fixture();
        Fixture second = fixture();

        var firstHistory = historyService.findHistory(
            first.investigationId(),
            first.supervisor().authentication()
        );

        assertEquals(1, firstHistory.size());

        assertTrue(
            firstHistory.stream().allMatch(entry ->
                entry.investigationId()
                    .equals(first.investigationId())
            )
        );

        assertFalse(
            firstHistory.stream().anyMatch(entry ->
                entry.investigationId()
                    .equals(second.investigationId())
            )
        );
    }

    @Test
    void readingHistoryDoesNotModifyRecords() {
        Fixture f = fixture();

        long historyBefore =
            historyCount(f.investigationId());

        long auditBefore =
            auditCount(f.investigationId());

        historyService.findHistory(
            f.investigationId(),
            f.supervisor().authentication()
        );

        historyService.findHistory(
            f.investigationId(),
            f.supervisor().authentication()
        );

        assertEquals(
            historyBefore,
            historyCount(f.investigationId())
        );

        assertEquals(
            auditBefore,
            auditCount(f.investigationId())
        );
    }
}
