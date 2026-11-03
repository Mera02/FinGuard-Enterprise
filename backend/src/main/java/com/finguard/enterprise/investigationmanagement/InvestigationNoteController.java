
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.investigationmanagement
    .InvestigationNoteService.NoteView;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(
    "/api/v1/investigations/{investigationId}/notes"
)
public class InvestigationNoteController {

    private final InvestigationNoteService service;

    public InvestigationNoteController(
            InvestigationNoteService service) {
        this.service = service;
    }

    public record CreateNoteRequest(String content) {}

    @PostMapping
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public ResponseEntity<NoteView> create(
            @PathVariable UUID investigationId,
            @RequestBody CreateNoteRequest request,
            Authentication authentication) {

        if (request == null) {
            throw new IllegalArgumentException(
                "Note content is required"
            );
        }

        NoteView created = service.addNote(
            investigationId,
            request.content(),
            authentication
        );

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(created);
    }

    @GetMapping
    @PreAuthorize(
        "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
    )
    public List<NoteView> list(
            @PathVariable UUID investigationId,
            Authentication authentication) {

        return service.findNotes(
            investigationId,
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
