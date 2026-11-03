
package com.finguard.enterprise.auditlogging;

import com.finguard.enterprise.auditlogging
    .AuditHistoryService.AuditEventView;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit")
public class AuditHistoryController {

    private static final Logger LOGGER =
        LoggerFactory.getLogger(
            AuditHistoryController.class
        );

    private final AuditHistoryService service;
    private final AuditLoggingService auditLoggingService;

    public AuditHistoryController(
            AuditHistoryService service,
            AuditLoggingService auditLoggingService) {

        this.service = service;
        this.auditLoggingService = auditLoggingService;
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

    // TASK-054:
    // Handle denied access from both method-level
    // authorization and the database-backed role guard.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> accessDenied(
            AccessDeniedException ignored) {

        Authentication authentication =
            SecurityContextHolder.getContext()
                .getAuthentication();

        if (authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof
                    AnonymousAuthenticationToken)) {

            try {
                // Record the denied attempt, not a success.
                // Never include credentials or session data.
                auditLoggingService.recordAuthorizationDenied(
                    authentication.getName(),
                    "OTHER_PROTECTED"
                );

            } catch (RuntimeException auditFailure) {

                // A failed audit write must never
                // accidentally grant access or return 500.
                LOGGER.error(
                    "Audit history authorization-denial "
                        + "recording failed (type={})",
                    auditFailure.getClass().getSimpleName()
                );
            }
        }

        return ResponseEntity
            .status(HttpStatus.FORBIDDEN)
            .body(Map.of(
                "code", "FORBIDDEN",
                "message", "Access denied"
            ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidFilter(
            IllegalArgumentException ignored) {

        return ResponseEntity
            .badRequest()
            .body(Map.of(
                "code", "INVALID_AUDIT_FILTER",
                "message", "Invalid audit history filter"
            ));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> databaseUnavailable(
            DataAccessException ignored) {

        // Do not expose database errors,
        // SQL statements or sensitive data.
        return ResponseEntity
            .status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of(
                "code", "AUDIT_UNAVAILABLE",
                "message",
                "Audit history is temporarily unavailable"
            ));
    }
}
