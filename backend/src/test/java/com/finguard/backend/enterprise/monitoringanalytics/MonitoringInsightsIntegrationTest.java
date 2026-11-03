
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.backend.BackendApplication;

import java.math.BigDecimal;
import java.time.LocalDate;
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
class MonitoringInsightsIntegrationTest {

    @Autowired JdbcClient jdbcClient;
    @Autowired MonitoringInsightsService service;

    private UUID transaction(OffsetDateTime timestamp) {
        UUID id = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                id, source_account_identifier,
                destination_account_identifier,
                amount, currency_code,
                transaction_timestamp
            )
            VALUES (
                :id, :source, 'TASK048-DEST',
                12000.0000, 'BAM', :timestamp
            )
            """)
            .param("id", id)
            .param("source", "TASK048-" + id)
            .param("timestamp", timestamp)
            .update();

        return id;
    }

    private UUID evaluation(
            UUID transactionId,
            String score,
            String category) {

        return jdbcClient.sql("""
            INSERT INTO finguard.fraud_evaluation (
                transaction_id, evaluated_at,
                risk_score, risk_category_code,
                risk_explanation
            )
            VALUES (
                :transactionId, CURRENT_TIMESTAMP,
                :score, :category,
                'TASK-048 monitoring fixture'
            )
            RETURNING id
            """)
            .param("transactionId", transactionId)
            .param("score", new BigDecimal(score))
            .param("category", category)
            .query(UUID.class)
            .single();
    }

    private void alert(UUID evaluationId, String severity) {
        jdbcClient.sql("""
            INSERT INTO finguard.fraud_alert (
                evaluation_id, status_code, severity_code
            )
            VALUES (:id, 'NEW', :severity)
            """)
            .param("id", evaluationId)
            .param("severity", severity)
            .update();
    }

    private Authentication actor(String role) {
        UUID id = UUID.randomUUID();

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
            .param("login", "task048-" + id)
            .param("role", role)
            .update();

        return new UsernamePasswordAuthenticationToken(
            id.toString(),
            "unused",
            List.of(
                new SimpleGrantedAuthority(
                    "ROLE_" + role
                )
            )
        );
    }

    @Test
    void riskAndSeverityDistributionsMatchStoredRecords() {
        var risksBefore = service.riskDistribution();
        var severityBefore = service.severityDistribution();

        OffsetDateTime now = OffsetDateTime.now(
            ZoneOffset.UTC);

        UUID low = transaction(now);
        UUID medium = transaction(now);
        UUID high = transaction(now);

        evaluation(low, "20.0000", "LOW");

        UUID mediumEval =
            evaluation(medium, "50.0000", "MEDIUM");

        UUID highEval =
            evaluation(high, "80.0000", "HIGH");

        alert(mediumEval, "ELEVATED");
        alert(highEval, "CRITICAL");

        var risksAfter = service.riskDistribution();
        var severityAfter = service.severityDistribution();

        assertEquals(
            risksBefore.low() + 1, risksAfter.low());
        assertEquals(
            risksBefore.medium() + 1, risksAfter.medium());
        assertEquals(
            risksBefore.high() + 1, risksAfter.high());

        assertEquals(
            severityBefore.elevated() + 1,
            severityAfter.elevated());

        assertEquals(
            severityBefore.critical() + 1,
            severityAfter.critical());
    }

    @Test
    void recentSuspiciousExcludesLowRiskAndOldRecords() {
        Authentication analyst = actor("FRAUD_ANALYST");

        OffsetDateTime now = OffsetDateTime.now(
            ZoneOffset.UTC);

        UUID qualifying = transaction(
            now.minusSeconds(2));

        UUID lowRisk = transaction(
            now.minusSeconds(3));

        UUID old = transaction(
            now.minusDays(10));

        evaluation(qualifying, "80.0000", "HIGH");
        evaluation(lowRisk, "20.0000", "LOW");
        evaluation(old, "80.0000", "HIGH");

        var result = service.recentSuspicious(analyst);

        assertTrue(result.stream().anyMatch(
            item -> item.transactionId().equals(qualifying)));

        assertFalse(result.stream().anyMatch(
            item -> item.transactionId().equals(lowRisk)));

        assertFalse(result.stream().anyMatch(
            item -> item.transactionId().equals(old)));

        assertTrue(result.size() <= 10);
    }

    @Test
    void supervisorCannotReadSuspiciousTransactionDetails() {
        Authentication supervisor = actor("SUPERVISOR");

        assertThrows(
            AccessDeniedException.class,
            () -> service.recentSuspicious(supervisor));
    }

    @Test
    void forgedAnalystRoleIsRejected() {
        Authentication supervisor = actor("SUPERVISOR");

        Authentication forged =
            new UsernamePasswordAuthenticationToken(
                supervisor.getName(),
                "unused",
                List.of(new SimpleGrantedAuthority(
                    "ROLE_FRAUD_ANALYST"))
            );

        assertThrows(
            AccessDeniedException.class,
            () -> service.recentSuspicious(forged));
    }

    @Test
    void dailyTrendsIncludeSevenDaysAndCorrectCounts() {
        var before = service.dailyTrends();

        assertEquals(7, before.size());

        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        for (int i = 0; i < 7; i++) {
            assertEquals(
                today.minusDays(6 - i),
                before.get(i).dayUtc());
        }

        OffsetDateTime now = OffsetDateTime.now(
            ZoneOffset.UTC);

        UUID todaysTransaction =
            transaction(now.minusSeconds(2));

        transaction(now.minusDays(1));

        UUID eval = evaluation(
            todaysTransaction, "50.0000", "MEDIUM");

        alert(eval, "ELEVATED");

        var after = service.dailyTrends();

        assertEquals(
            before.get(6).transactionCount() + 1,
            after.get(6).transactionCount());

        assertEquals(
            before.get(5).transactionCount() + 1,
            after.get(5).transactionCount());

        assertEquals(
            before.get(6).alertCount() + 1,
            after.get(6).alertCount());
    }
}
