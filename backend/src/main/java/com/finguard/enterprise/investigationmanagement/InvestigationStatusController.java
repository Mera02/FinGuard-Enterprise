
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.investigationmanagement
    .InvestigationStatusService.StatusResult;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/investigations")
public class InvestigationStatusController {

    private final InvestigationStatusService service;

    public InvestigationStatusController(
            InvestigationStatusService service) {
        this.service = service;
    }

    public record StatusRequest(String statusCode) {}

    @PatchMapping("/{investigationId}/status")
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public StatusResult changeStatus(
            @PathVariable UUID investigationId,
            @RequestBody StatusRequest request,
            Authentication authentication) {

        if (request == null) {
            throw new IllegalArgumentException(
                "Status is required"
            );
        }

        return service.changeStatus(
            investigationId,
            request.statusCode(),
            authentication
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(
            IllegalArgumentException ex) {

        return ResponseEntity
            .badRequest()
            .body(Map.of("message", ex.getMessage()));
    }
}
