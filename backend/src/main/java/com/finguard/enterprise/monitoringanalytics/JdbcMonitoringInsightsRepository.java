
package com.finguard.enterprise.monitoringanalytics;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMonitoringInsightsRepository {

    private final JdbcClient jdbcClient;

    public JdbcMonitoringInsightsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record RiskDistribution(
            long low,
            long medium,
            long high) {
        public RiskDistribution {
            if (low < 0 || medium < 0 || high < 0) {
                throw new IllegalArgumentException(
                    "Risk counts cannot be negative");
            }
        }
    }

    public record SeverityDistribution(
            long elevated,
            long critical) {
        public SeverityDistribution {
            if (elevated < 0 || critical < 0) {
                throw new IllegalArgumentException(
                    "Severity counts cannot be negative");
            }
        }
    }

    public record RecentSuspiciousTransaction(
            UUID transactionId,
            Instant transactionTimestamp,
            BigDecimal amount,
            String currencyCode,
            BigDecimal riskScore,
            String riskCategoryCode) {
    }

    public record DailyTrend(
            LocalDate dayUtc,
            long transactionCount,
            long alertCount) {
    }

    public RiskDistribution loadRiskDistribution() {
        return jdbcClient.sql("""
            SELECT
                COUNT(*) AS total,
                COUNT(*) FILTER (
                    WHERE risk_category_code = 'LOW'
                ) AS low_count,
                COUNT(*) FILTER (
                    WHERE risk_category_code = 'MEDIUM'
                ) AS medium_count,
                COUNT(*) FILTER (
                    WHERE risk_category_code = 'HIGH'
                ) AS high_count
            FROM finguard.fraud_evaluation
            """)
            .query((rs, rowNum) -> {
                long total = rs.getLong("total");
                long low = rs.getLong("low_count");
                long medium = rs.getLong("medium_count");
                long high = rs.getLong("high_count");

                if (total != low + medium + high) {
                    throw new IllegalStateException(
                        "Unknown stored risk category");
                }

                return new RiskDistribution(low, medium, high);
            })
            .single();
    }

    public SeverityDistribution loadSeverityDistribution() {
        return jdbcClient.sql("""
            SELECT
                COUNT(*) AS total,
                COUNT(*) FILTER (
                    WHERE severity_code = 'ELEVATED'
                ) AS elevated_count,
                COUNT(*) FILTER (
                    WHERE severity_code = 'CRITICAL'
                ) AS critical_count
            FROM finguard.fraud_alert
            """)
            .query((rs, rowNum) -> {
                long total = rs.getLong("total");
                long elevated = rs.getLong("elevated_count");
                long critical = rs.getLong("critical_count");

                if (total != elevated + critical) {
                    throw new IllegalStateException(
                        "Unknown stored alert severity");
                }

                return new SeverityDistribution(
                    elevated, critical);
            })
            .single();
    }

    public List<RecentSuspiciousTransaction> loadRecent(
            Instant startInclusive,
            Instant endInclusive) {

        return jdbcClient.sql("""
            SELECT
                t.id AS transaction_id,
                t.transaction_timestamp,
                t.amount,
                t.currency_code,
                fe.risk_score,
                fe.risk_category_code
            FROM finguard.synthetic_transaction t
            JOIN finguard.fraud_evaluation fe
              ON fe.transaction_id = t.id
            WHERE t.transaction_timestamp >= :startTime
              AND t.transaction_timestamp <= :endTime
              AND fe.risk_score >= 50.0000
            ORDER BY
                t.transaction_timestamp DESC,
                t.id DESC
            LIMIT 10
            """)
            .param(
                "startTime",
                OffsetDateTime.ofInstant(
                    startInclusive, ZoneOffset.UTC))
            .param(
                "endTime",
                OffsetDateTime.ofInstant(
                    endInclusive, ZoneOffset.UTC))
            .query((rs, rowNum) ->
                new RecentSuspiciousTransaction(
                    rs.getObject("transaction_id", UUID.class),
                    rs.getObject(
                        "transaction_timestamp",
                        OffsetDateTime.class).toInstant(),
                    rs.getBigDecimal("amount"),
                    rs.getString("currency_code"),
                    rs.getBigDecimal("risk_score"),
                    rs.getString("risk_category_code")
                ))
            .list();
    }

    public List<DailyTrend> loadDailyTrends(
            LocalDate firstDay,
            Instant endExclusive) {

        Instant startInclusive =
            firstDay.atStartOfDay()
                .toInstant(ZoneOffset.UTC);

        return jdbcClient.sql("""
            WITH days AS (
                SELECT
                    CAST(:startDay AS date) + d.n
                        AS day_utc
                FROM generate_series(0, 6) AS d(n)
            ),
            transaction_counts AS (
                SELECT
                    (transaction_timestamp
                        AT TIME ZONE 'UTC')::date
                        AS day_utc,
                    COUNT(*) AS total
                FROM finguard.synthetic_transaction
                WHERE transaction_timestamp >= :startTime
                  AND transaction_timestamp < :endTime
                GROUP BY 1
            ),
            alert_counts AS (
                SELECT
                    (created_at
                        AT TIME ZONE 'UTC')::date
                        AS day_utc,
                    COUNT(*) AS total
                FROM finguard.fraud_alert
                WHERE created_at >= :startTime
                  AND created_at < :endTime
                GROUP BY 1
            )
            SELECT
                d.day_utc,
                COALESCE(t.total, 0)
                    AS transaction_count,
                COALESCE(a.total, 0)
                    AS alert_count
            FROM days d
            LEFT JOIN transaction_counts t
              ON t.day_utc = d.day_utc
            LEFT JOIN alert_counts a
              ON a.day_utc = d.day_utc
            ORDER BY d.day_utc
            """)
            .param("startDay", firstDay)
            .param(
                "startTime",
                OffsetDateTime.ofInstant(
                    startInclusive, ZoneOffset.UTC))
            .param(
                "endTime",
                OffsetDateTime.ofInstant(
                    endExclusive, ZoneOffset.UTC))
            .query((rs, rowNum) ->
                new DailyTrend(
                    rs.getObject("day_utc", LocalDate.class),
                    rs.getLong("transaction_count"),
                    rs.getLong("alert_count")
                ))
            .list();
    }
}
