
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.enterprise.monitoringanalytics
    .JdbcMonitoringSummaryRepository.MonitoringSummary;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MonitoringAnalyticsServiceTest {

    @Test
    void emptyDatasetProducesZeroCounts() {
        var repository =
            mock(JdbcMonitoringSummaryRepository.class);

        var empty = new MonitoringSummary(0, 0, 0, 0);

        when(repository.loadSummary()).thenReturn(empty);

        var service = new MonitoringAnalyticsService(
            repository
        );

        assertEquals(empty, service.getSummary());

        verify(repository).loadSummary();
    }

    @Test
    void negativeMetricsAreRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new MonitoringSummary(-1, 0, 0, 0)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new MonitoringSummary(0, -1, 0, 0)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new MonitoringSummary(0, 0, -1, 0)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new MonitoringSummary(0, 0, 0, -1)
        );
    }
}
