
package com.finguard.enterprise.investigationmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement.AlertUniquenessService;
import com.finguard.enterprise.fraudevaluation.FraudEvaluationPersistenceService;
import com.finguard.enterprise.fraudevaluation.FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation.FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.riskscoring.RiskScoringService;
import com.finguard.enterprise.investigationmanagement.InvestigationNoteService.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class InvestigationNoteIntegrationTest {

    @Autowired JdbcClient jdbcClient;
    @Autowired RiskScoringService scoringService;
    @Autowired FraudEvaluationPersistenceService persistenceService;
    @Autowired AlertUniquenessService alertService;
    @Autowired InvestigationCreationService creationService;
    @Autowired InvestigationNoteService noteService;

    private record Actor(
        UUID id,
        Authentication authentication
    ) {}

    private Actor actor(String role) {
        UUID id = UUID.randomUUID();
        String login = "task043-" + id;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id, login_identifier,
                password_verifier, role_code
            )
            VALUES (
                :id, :login, 'test-verifier', :role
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

        return new Actor(id, authentication);
    }

    private UUID investigation(Authentication analyst) {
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
                :id, :source, 'TASK043-DEST',
                15000.0000, 'BAM', :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "TASK043-" + transactionId)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        var assessment = scoringService.assess(
            new RuleSetResult(
                transactionId,
                List.of(
                    new FraudRuleOutcome(
                        "HIGH_AMOUNT_BAM",
                        true,
                        new BigDecimal("50.0000"),
                        "High amount triggered."
                    ),
                    new FraudRuleOutcome(
                        "SOURCE_VELOCITY_60M",
                        false,
                        new BigDecimal("0.0000"),
                        "Velocity did not trigger."
                    ),
                    new FraudRuleOutcome(
                        "OFF_HOURS_UTC",
                        false,
                        new BigDecimal("0.0000"),
                        "Off hours did not trigger."
                    )
                )
            )
        );

        UUID evaluationId =
            persistenceService.saveCompleted(assessment);

        UUID alertId = alertService
            .createIfQualified(evaluationId)
            .orElseThrow()
            .alertId();

        jdbcClient.sql("""
            UPDATE finguard.fraud_alert
            SET status_code = 'IN_REVIEW'
            WHERE id = :alertId
            """)
            .param("alertId", alertId)
            .update();

        return creationService
            .create(alertId, analyst)
            .investigationId();
    }

    private void setStatus(UUID id, String status) {
        jdbcClient.sql("""
            UPDATE finguard.investigation
            SET status_code = :status
            WHERE id = :id
            """)
            .param("id", id)
            .param("status", status)
            .update();
    }

    
    @Test
    void analystCanStoreAndRetrieveNote() {

        Actor analyst = actor("FRAUD_ANALYST");
        UUID id = investigation(analyst.authentication());

        // 1. Create investigation note
        var created = noteService.addNote(
            id,
            "Suspicious transaction pattern detected.",
            analyst.authentication()
        );

        // 2. Verify the created note
        assertNotNull(created.noteId());
        assertEquals(id, created.investigationId());
        assertEquals(analyst.id(), created.authorUserId());
        assertNotNull(created.createdAt());

        // 3. Retrieve the stored note
        var notes = noteService.findNotes(
            id,
            analyst.authentication()
        );

        assertEquals(1, notes.size());
        assertEquals(created, notes.get(0));

        // 4. Verify the audit event was recorded
        long auditCount = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE event_type = 'INVESTIGATION_NOTE_ADDED'
            AND resource_type = 'INVESTIGATION'
            AND resource_identifier = :id
            AND actor_user_id = :actorId
            AND outcome_code = 'SUCCESS'
            """)
            .param("id", id.toString())
            .param("actorId", analyst.id())
            .query(Long.class)
            .single();

        assertEquals(1L, auditCount);
    }


    @Test
    void inProgressInvestigationAcceptsNote() {
        Actor analyst = actor("FRAUD_ANALYST");
        UUID id = investigation(analyst.authentication());

        setStatus(id, "IN_PROGRESS");

        var created = noteService.addNote(
            id,
            "Additional transaction evidence reviewed.",
            analyst.authentication()
        );

        assertEquals(id, created.investigationId());
    }

    @Test
    void closedInvestigationRejectsNewNotes() {
        Actor analyst = actor("FRAUD_ANALYST");
        UUID id = investigation(analyst.authentication());

        setStatus(id, "CLOSED");

        assertThrows(
            NoteConflictException.class,
            () -> noteService.addNote(
                id,
                "This must not be stored.",
                analyst.authentication()
            )
        );
    }

    @Test
    void blankAndNullNotesAreRejected() {
        Actor analyst = actor("FRAUD_ANALYST");
        UUID id = investigation(analyst.authentication());

        assertThrows(
            IllegalArgumentException.class,
            () -> noteService.addNote(
                id, "   ", analyst.authentication()
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> noteService.addNote(
                id, null, analyst.authentication()
            )
        );
    }

    @Test
    void supervisorCannotCreateNote() {
        Actor analyst = actor("FRAUD_ANALYST");
        Actor supervisor = actor("SUPERVISOR");
        UUID id = investigation(analyst.authentication());

        assertThrows(
            AccessDeniedException.class,
            () -> noteService.addNote(
                id,
                "Unauthorized supervisor note.",
                supervisor.authentication()
            )
        );
    }

    @Test
    void supervisorCanReadNotes() {
        Actor analyst = actor("FRAUD_ANALYST");
        Actor supervisor = actor("SUPERVISOR");
        UUID id = investigation(analyst.authentication());

        noteService.addNote(
            id,
            "Analyst investigation finding.",
            analyst.authentication()
        );

        var notes = noteService.findNotes(
            id,
            supervisor.authentication()
        );

        assertEquals(1, notes.size());
        assertEquals(
            "Analyst investigation finding.",
            notes.get(0).content()
        );
    }

    @Test
    void administratorCannotCreateOrReadNotes() {
        Actor analyst = actor("FRAUD_ANALYST");
        Actor admin = actor("ADMINISTRATOR");
        UUID id = investigation(analyst.authentication());

        assertThrows(
            AccessDeniedException.class,
            () -> noteService.addNote(
                id, "Unauthorized.", admin.authentication()
            )
        );

        assertThrows(
            AccessDeniedException.class,
            () -> noteService.findNotes(
                id, admin.authentication()
            )
        );
    }

    @Test
    void nonexistentInvestigationIsRejected() {
        Actor analyst = actor("FRAUD_ANALYST");
        UUID nonexistentId = UUID.randomUUID();

        assertThrows(
            InvestigationNotFoundException.class,
            () -> noteService.addNote(
                nonexistentId,
                "Valid content.",
                analyst.authentication()
            )
        );

        assertThrows(
            InvestigationNotFoundException.class,
            () -> noteService.findNotes(
                nonexistentId,
                analyst.authentication()
            )
        );
    }

    @Test
    void existingNotesRemainReadableAfterClosure() {
        Actor analyst = actor("FRAUD_ANALYST");
        UUID id = investigation(analyst.authentication());

        noteService.addNote(
            id,
            "Finding recorded before closure.",
            analyst.authentication()
        );

        setStatus(id, "CLOSED");

        var notes = noteService.findNotes(
            id,
            analyst.authentication()
        );

        assertEquals(1, notes.size());
        assertEquals(
            "Finding recorded before closure.",
            notes.get(0).content()
        );
    }
}
