
package com.finguard.enterprise.alertmanagement;

import com.finguard.enterprise.alertmanagement
    .FraudAlertReadService.AlertSummary;
import com.finguard.enterprise.alertmanagement
    .FraudAlertManagementService.StatusResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/alerts")
@PreAuthorize(
    "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
)
public class FraudAlertManagementController {

    private final FraudAlertManagementService service;

    public FraudAlertManagementController(
            FraudAlertManagementService service) {
        this.service = service;
    }

    public record StatusRequest(String statusCode) {}

    @GetMapping("/search")
    public List<AlertSummary> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String severity) {

        return service.findFiltered(status, severity);
    }

    @PatchMapping("/{alertId}/status")
    public StatusResult updateStatus(
            @PathVariable UUID alertId,
            @RequestBody StatusRequest request,
            Authentication authentication) {

        return service.changeStatus(
            alertId,
            request.statusCode(),
            authentication
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            invalidRequest(IllegalArgumentException ex) {

        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(Map.of("message", ex.getMessage()));
    }
}
