
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.backend.BackendApplication;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringSummaryRepository.MonitoringSummary;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class MonitoringSummaryIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MonitoringAnalyticsService service;

    private UUID createTransaction() {

        UUID id = UUID.randomUUID();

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
                'TASK047-DEST',
                12000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", id)
            .param("source", "TASK047-" + id)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        return id;
    }

    private UUID createEvaluation(UUID transactionId) {

        return jdbcClient.sql("""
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
                'TASK-047 monitoring test'
            )
            RETURNING id
            """)
            .param("transactionId", transactionId)
            .query(UUID.class)
            .single();
    }

    private UUID createAlert(UUID evaluationId) {

        return jdbcClient.sql("""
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
    }

    private UUID createInvestigation(UUID alertId) {

        return jdbcClient.sql("""
            INSERT INTO finguard.investigation (
                originating_alert_id,
                status_code
            )
            VALUES (
                :alertId,
                'OPEN'
            )
            RETURNING id
            """)
            .param("alertId", alertId)
            .query(UUID.class)
            .single();
    }

    private UUID createFullMonitoringFixture() {

        UUID transactionId = createTransaction();
        UUID evaluationId = createEvaluation(transactionId);
        UUID alertId = createAlert(evaluationId);

        return createInvestigation(alertId);
    }

    @Test
    void summaryMatchesIndependentDatabaseCounts() {

        MonitoringSummary actual = service.getSummary();

        long transactions = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.synthetic_transaction
            """)
            .query(Long.class)
            .single();

        long evaluations = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_evaluation
            """)
            .query(Long.class)
            .single();

        long alerts = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.fraud_alert
            """)
            .query(Long.class)
            .single();

        long active = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.investigation
            WHERE status_code IN ('OPEN', 'IN_PROGRESS')
            """)
            .query(Long.class)
            .single();

        assertEquals(
            new MonitoringSummary(
                transactions,
                evaluations,
                alerts,
                active
            ),
            actual
        );
    }

    @Test
    void newRecordsIncreaseAllFourMetrics() {

        MonitoringSummary before = service.getSummary();

        createFullMonitoringFixture();

        MonitoringSummary after = service.getSummary();

        assertEquals(
            before.totalTransactions() + 1,
            after.totalTransactions()
        );

        assertEquals(
            before.completedEvaluations() + 1,
            after.completedEvaluations()
        );

        assertEquals(
            before.totalAlerts() + 1,
            after.totalAlerts()
        );

        assertEquals(
            before.activeInvestigations() + 1,
            after.activeInvestigations()
        );
    }

    @Test
    void inProgressInvestigationRemainsActive() {

        MonitoringSummary before = service.getSummary();

        UUID investigationId = createFullMonitoringFixture();

        jdbcClient.sql("""
            UPDATE finguard.investigation
            SET status_code = 'IN_PROGRESS'
            WHERE id = :id
            """)
            .param("id", investigationId)
            .update();

        MonitoringSummary after = service.getSummary();

        assertEquals(
            before.activeInvestigations() + 1,
            after.activeInvestigations()
        );
    }

    @Test
    void closedInvestigationIsNotActive() {

        MonitoringSummary before = service.getSummary();

        UUID investigationId = createFullMonitoringFixture();

        jdbcClient.sql("""
            UPDATE finguard.investigation
            SET status_code = 'CLOSED'
            WHERE id = :id
            """)
            .param("id", investigationId)
            .update();

        MonitoringSummary after = service.getSummary();

        assertEquals(
            before.activeInvestigations(),
            after.activeInvestigations()
        );

        assertEquals(
            before.totalAlerts() + 1,
            after.totalAlerts()
        );
    }

    @Test
    void transactionWithoutEvaluationIsCountedOnlyOnce() {

        MonitoringSummary before = service.getSummary();

        createTransaction();

        MonitoringSummary after = service.getSummary();

        assertEquals(
            before.totalTransactions() + 1,
            after.totalTransactions()
        );

        assertEquals(
            before.completedEvaluations(),
            after.completedEvaluations()
        );

        assertEquals(
            before.totalAlerts(),
            after.totalAlerts()
        );

        assertEquals(
            before.activeInvestigations(),
            after.activeInvestigations()
        );
    }
}
