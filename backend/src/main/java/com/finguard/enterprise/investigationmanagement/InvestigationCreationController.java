
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.investigationmanagement
    .InvestigationCreationService.CreatedInvestigation;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/investigations")
public class InvestigationCreationController {

    private final InvestigationCreationService service;

    public InvestigationCreationController(
            InvestigationCreationService service) {
        this.service = service;
    }

    public record CreateRequest(UUID alertId) {}

    @PostMapping
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public ResponseEntity<CreatedInvestigation> create(
            @RequestBody CreateRequest request,
            Authentication authentication) {

        if (request == null || request.alertId() == null) {
            throw new IllegalArgumentException(
                "Alert ID is required"
            );
        }

        CreatedInvestigation result = service.create(
            request.alertId(),
            authentication
        );

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(result);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(
            IllegalArgumentException ex) {

        return ResponseEntity
            .badRequest()
            .body(Map.of("message", ex.getMessage()));
    }
}
