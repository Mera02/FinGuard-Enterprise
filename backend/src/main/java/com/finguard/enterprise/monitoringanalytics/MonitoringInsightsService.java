
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.DailyTrend;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.RecentSuspiciousTransaction;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.RiskDistribution;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.SeverityDistribution;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonitoringInsightsService {

    private final JdbcMonitoringInsightsRepository repository;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    @Autowired
    public MonitoringInsightsService(
            JdbcMonitoringInsightsRepository repository,
            JdbcClient jdbcClient) {
        this(repository, jdbcClient, Clock.systemUTC());
    }

    MonitoringInsightsService(
            JdbcMonitoringInsightsRepository repository,
            JdbcClient jdbcClient,
            Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.jdbcClient = Objects.requireNonNull(jdbcClient);
        this.clock = Objects.requireNonNull(clock);
    }

    @Transactional(readOnly = true)
    public RiskDistribution riskDistribution() {
        return repository.loadRiskDistribution();
    }

    @Transactional(readOnly = true)
    public SeverityDistribution severityDistribution() {
        return repository.loadSeverityDistribution();
    }

    
    @Transactional(readOnly = true)
    public List<DailyTrend> dailyTrends() {

        LocalDate today = LocalDate.now(clock);

        LocalDate firstDay = today.minusDays(6);

        Instant endExclusive = today
            .plusDays(1)
            .atStartOfDay()
            .toInstant(ZoneOffset.UTC);

        return repository.loadDailyTrends(
            firstDay,
            endExclusive
        );
    }


    @Transactional(readOnly = true)
    public List<RecentSuspiciousTransaction>
            recentSuspicious(Authentication authentication) {

        requireFraudAnalyst(authentication);

        Instant now = clock.instant();

        Instant start = LocalDate
            .ofInstant(now, ZoneOffset.UTC)
            .minusDays(6)
            .atStartOfDay()
            .toInstant(ZoneOffset.UTC);

        return repository.loadRecent(start, now);
    }

    private void requireFraudAnalyst(
            Authentication authentication) {

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication required");
        }

        String principal = authentication.getName();

        boolean sessionHasRole =
            authentication.getAuthorities()
                .stream()
                .anyMatch(a ->
                    "ROLE_FRAUD_ANALYST"
                        .equals(a.getAuthority()));

        if (!sessionHasRole) {
            throw new AccessDeniedException(
                "Fraud Analyst permission required");
        }

        String storedRole = jdbcClient.sql("""
            SELECT role_code
            FROM finguard.user_account
            WHERE id::text = :principal
               OR login_identifier = :principal
            """)
            .param("principal", principal)
            .query(String.class)
            .optional()
            .orElseThrow(() ->
                new AccessDeniedException(
                    "Authenticated account not found"));

        if (!"FRAUD_ANALYST".equals(storedRole)) {
            throw new AccessDeniedException(
                "Stored user role does not permit access");
        }
    }
}
