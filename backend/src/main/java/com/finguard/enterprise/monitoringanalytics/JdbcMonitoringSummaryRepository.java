
package com.finguard.enterprise.monitoringanalytics;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMonitoringSummaryRepository {

    private final JdbcClient jdbcClient;

    public JdbcMonitoringSummaryRepository(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record MonitoringSummary(
            long totalTransactions,
            long completedEvaluations,
            long totalAlerts,
            long activeInvestigations
    ) {
        public MonitoringSummary {
            if (totalTransactions < 0 ||
                    completedEvaluations < 0 ||
                    totalAlerts < 0 ||
                    activeInvestigations < 0) {

                throw new IllegalArgumentException(
                    "Monitoring counts cannot be negative"
                );
            }
        }
    }

    public MonitoringSummary loadSummary() {

        // One SQL statement provides a consistent
        // READ COMMITTED snapshot for all four counts.
        return jdbcClient.sql("""
            SELECT
                (
                    SELECT COUNT(*)
                    FROM finguard.synthetic_transaction
                ) AS total_transactions,

                (
                    SELECT COUNT(*)
                    FROM finguard.fraud_evaluation
                ) AS completed_evaluations,

                (
                    SELECT COUNT(*)
                    FROM finguard.fraud_alert
                ) AS total_alerts,

                (
                    SELECT COUNT(*)
                    FROM finguard.investigation
                    WHERE status_code IN (
                        'OPEN',
                        'IN_PROGRESS'
                    )
                ) AS active_investigations
            """)
            .query((rs, rowNum) ->
                new MonitoringSummary(
                    rs.getLong("total_transactions"),
                    rs.getLong("completed_evaluations"),
                    rs.getLong("total_alerts"),
                    rs.getLong("active_investigations")
                )
            )
            .single();
    }
}
