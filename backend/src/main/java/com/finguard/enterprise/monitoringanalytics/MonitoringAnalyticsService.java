
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringSummaryRepository.MonitoringSummary;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MonitoringAnalyticsService {

    private final JdbcMonitoringSummaryRepository repository;

    public MonitoringAnalyticsService(
            JdbcMonitoringSummaryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public MonitoringSummary getSummary() {
        return repository.loadSummary();
    }
}
