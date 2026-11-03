
package com.finguard.enterprise.auditlogging;

import com.finguard.enterprise.auditlogging
    .AuditHistoryService.AuditEventView;

import java.util.List;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditHistoryController {

    private final AuditHistoryService service;

    public AuditHistoryController(
            AuditHistoryService service) {
        this.service = service;
    }

    @GetMapping("/history")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public List<AuditEventView> history(
            @RequestParam(required = false)
                String eventType,
            @RequestParam(required = false)
                String outcomeCode,
            Authentication authentication) {

        return service.findHistory(
            eventType,
            outcomeCode,
            authentication
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>>
            invalidFilter(IllegalArgumentException ignored) {

        return ResponseEntity
            .badRequest()
            .body(Map.of(
                "code", "INVALID_AUDIT_FILTER",
                "message", "Invalid audit history filter"
            ));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>>
            databaseUnavailable(DataAccessException ignored) {

        // Do not expose SQL, database connection data,
        // credentials, or internal exception messages.
        return ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "code", "AUDIT_UNAVAILABLE",
                "message",
                "Audit history is temporarily unavailable"
            ));
    }
}
