
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.alertmanagement
    .FraudAlertReadService.AlertDetails;
import com.finguard.enterprise.alertmanagement
    .FraudAlertReadService.AlertSummary;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alerts")
@PreAuthorize(
    "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
)
public class FraudAlertController {

    private final FraudAlertReadService service;

    public FraudAlertController(
            FraudAlertReadService service) {
        this.service = service;
    }

    @GetMapping
    public List<AlertSummary> list() {
        return service.findRecent();
    }

    @GetMapping("/{alertId}")
    public ResponseEntity<AlertDetails> details(
            @PathVariable UUID alertId) {

        return service.findById(alertId)
            .map(ResponseEntity::ok)
            .orElseGet(() ->
                ResponseEntity.notFound().build()
            );
    }
}
