
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringSummaryRepository.MonitoringSummary;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.RiskDistribution;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.SeverityDistribution;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.DailyTrend;
import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringInsightsRepository.RecentSuspiciousTransaction;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/monitoring")
public class MonitoringController {

    private final MonitoringAnalyticsService analyticsService;
    private final MonitoringInsightsService insightsService;

    public MonitoringController(
            MonitoringAnalyticsService analyticsService,
            MonitoringInsightsService insightsService) {

        this.analyticsService = analyticsService;
        this.insightsService = insightsService;
    }

    @GetMapping("/summary")
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public MonitoringSummary summary() {
        return analyticsService.getSummary();
    }

    @GetMapping("/risk-distribution")
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public RiskDistribution riskDistribution() {
        return insightsService.riskDistribution();
    }

    @GetMapping("/severity-distribution")
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public SeverityDistribution severityDistribution() {
        return insightsService.severityDistribution();
    }

    @GetMapping("/trends")
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public List<DailyTrend> trends() {
        return insightsService.dailyTrends();
    }

    @GetMapping("/recent-suspicious")
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public List<RecentSuspiciousTransaction> recentSuspicious(
            Authentication authentication) {

        return insightsService.recentSuspicious(authentication);
    }
}
