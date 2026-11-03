
package com.finguard.enterprise.investigationmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement.AlertUniquenessService;
import com.finguard.enterprise.fraudevaluation.FraudEvaluationPersistenceService;
import com.finguard.enterprise.fraudevaluation.FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation.FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.riskscoring.RiskScoringService;
import com.finguard.enterprise.investigationmanagement.InvestigationCreationService.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
class InvestigationCreationIntegrationTest {

    @Autowired JdbcClient jdbcClient;
    @Autowired RiskScoringService scoringService;
    @Autowired FraudEvaluationPersistenceService persistenceService;
    @Autowired AlertUniquenessService alertService;
    @Autowired InvestigationCreationService service;

    private record Fixture(
        UUID transactionId,
        UUID evaluationId,
        UUID alertId
    ) {}

    private final List<Fixture> fixtures = new ArrayList<>();
    private final List<UUID> actorIds = new ArrayList<>();

    private Authentication actor(String role) {
        UUID id = UUID.randomUUID();
        actorIds.add(id);

        String login = "task041-" + id;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id, login_identifier,
                password_verifier, role_code
            )
            VALUES (:id, :login, 'test-verifier', :role)
            """)
            .param("id", id)
            .param("login", login)
            .param("role", role)
            .update();

        return new UsernamePasswordAuthenticationToken(
            login,
            "unused",
            List.of(new SimpleGrantedAuthority("ROLE_" + role))
        );
    }

    private Fixture alert(String status) {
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
                :id, :source, 'TASK041-DEST',
                15000.0000, 'BAM', :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "TASK041-" + transactionId)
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
            SET status_code = :status
            WHERE id = :alertId
            """)
            .param("status", status)
            .param("alertId", alertId)
            .update();

        Fixture fixture = new Fixture(
            transactionId, evaluationId, alertId
        );
        fixtures.add(fixture);
        return fixture;
    }

    private long investigationCount(UUID alertId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.investigation
            WHERE originating_alert_id = :alertId
            """)
            .param("alertId", alertId)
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

    @Test
    void analystCreatesOpenInvestigationWithHistoryAndAudit() {
        Fixture f = alert("IN_REVIEW");
        Authentication analyst = actor("FRAUD_ANALYST");

        var result = service.create(f.alertId(), analyst);

        assertEquals(f.alertId(), result.alertId());
        assertEquals("OPEN", result.statusCode());
        assertEquals(1L, investigationCount(f.alertId()));
        assertEquals(1L, historyCount(result.investigationId()));
        assertEquals(1L, auditCount(result.investigationId()));
    }

    @Test
    void newAlertCannotBeInvestigated() {
        Fixture f = alert("NEW");
        Authentication analyst = actor("FRAUD_ANALYST");

        assertThrows(
            InvestigationConflictException.class,
            () -> service.create(f.alertId(), analyst)
        );

        assertEquals(0L, investigationCount(f.alertId()));
    }

    @Test
    void closedAlertCannotBeInvestigated() {
        Fixture f = alert("CLOSED");
        Authentication analyst = actor("FRAUD_ANALYST");

        assertThrows(
            InvestigationConflictException.class,
            () -> service.create(f.alertId(), analyst)
        );

        assertEquals(0L, investigationCount(f.alertId()));
    }

    @Test
    void supervisorAndAdministratorCannotCreate() {
        Fixture f = alert("IN_REVIEW");
        Authentication supervisor = actor("SUPERVISOR");
        Authentication admin = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> service.create(f.alertId(), supervisor)
        );

        assertThrows(
            AccessDeniedException.class,
            () -> service.create(f.alertId(), admin)
        );

        assertEquals(0L, investigationCount(f.alertId()));
    }

    @Test
    void nonexistentAlertIsRejected() {
        Authentication analyst = actor("FRAUD_ANALYST");

        assertThrows(
            AlertNotFoundException.class,
            () -> service.create(UUID.randomUUID(), analyst)
        );
    }

    @Test
    void duplicateCreationIsRejected() {
        Fixture f = alert("IN_REVIEW");
        Authentication analyst = actor("FRAUD_ANALYST");

        var first = service.create(f.alertId(), analyst);

        assertThrows(
            InvestigationConflictException.class,
            () -> service.create(f.alertId(), analyst)
        );

        assertEquals(1L, investigationCount(f.alertId()));
        assertEquals(1L, historyCount(first.investigationId()));
        assertEquals(1L, auditCount(first.investigationId()));
    }

    @Test
    void separateAlertsCanHaveSeparateInvestigations() {
        Fixture first = alert("IN_REVIEW");
        Fixture second = alert("IN_REVIEW");
        Authentication analyst = actor("FRAUD_ANALYST");

        var one = service.create(first.alertId(), analyst);
        var two = service.create(second.alertId(), analyst);

        assertNotEquals(
            one.investigationId(),
            two.investigationId()
        );
    }

    @Test
    void concurrentCreationProducesOneInvestigation()
            throws Exception {

        Fixture f = alert("IN_REVIEW");
        Authentication analyst = actor("FRAUD_ANALYST");

        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);

        try {
            Callable<Object> attempt = () -> {
                start.await();

                try {
                    return service.create(f.alertId(), analyst);
                } catch (InvestigationConflictException ex) {
                    return ex;
                }
            };

            var first = executor.submit(attempt);
            var second = executor.submit(attempt);

            start.countDown();

            List<Object> results = List.of(
                first.get(20, TimeUnit.SECONDS),
                second.get(20, TimeUnit.SECONDS)
            );

            assertEquals(
                1L,
                results.stream()
                    .filter(CreatedInvestigation.class::isInstance)
                    .count()
            );

            assertEquals(
                1L,
                results.stream()
                    .filter(InvestigationConflictException.class::isInstance)
                    .count()
            );

            assertEquals(1L, investigationCount(f.alertId()));

        } finally {
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @AfterEach
    void cleanup() {
        for (Fixture f : fixtures) {
            jdbcClient.sql("""
                DELETE FROM finguard.audit_event
                WHERE resource_type = 'INVESTIGATION'
                  AND resource_identifier IN (
                    SELECT i.id::text
                    FROM finguard.investigation i
                    WHERE i.originating_alert_id = :alertId
                  )
                """)
                .param("alertId", f.alertId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.investigation_decision_entry
                WHERE investigation_id IN (
                    SELECT id
                    FROM finguard.investigation
                    WHERE originating_alert_id = :alertId
                )
                """)
                .param("alertId", f.alertId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.investigation
                WHERE originating_alert_id = :alertId
                """)
                .param("alertId", f.alertId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_alert
                WHERE id = :alertId
                """)
                .param("alertId", f.alertId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.rule_evaluation
                WHERE evaluation_id = :evaluationId
                """)
                .param("evaluationId", f.evaluationId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.fraud_evaluation
                WHERE id = :evaluationId
                """)
                .param("evaluationId", f.evaluationId())
                .update();

            jdbcClient.sql("""
                DELETE FROM finguard.synthetic_transaction
                WHERE id = :transactionId
                """)
                .param("transactionId", f.transactionId())
                .update();
        }

        for (UUID actorId : actorIds) {
            jdbcClient.sql("""
                DELETE FROM finguard.user_account
                WHERE id = :id
                """)
                .param("id", actorId)
                .update();
        }
    }
}
