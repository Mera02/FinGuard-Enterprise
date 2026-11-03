
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.investigationmanagement.InvestigationReadService.InvestigationDetails;
import com.finguard.enterprise.investigationmanagement.InvestigationReadService.InvestigationSummary;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/investigations")
@PreAuthorize(
    "hasAnyRole('FRAUD_ANALYST', 'SUPERVISOR')"
)
public class InvestigationReadController {

    private final InvestigationReadService service;

    public InvestigationReadController(
            InvestigationReadService service) {
        this.service = service;
    }

    @GetMapping
    public List<InvestigationSummary> list(
            Authentication authentication) {

        return service.findRecent(authentication);
    }

    @GetMapping("/{investigationId}")
    public ResponseEntity<InvestigationDetails> details(
            @PathVariable UUID investigationId,
            Authentication authentication) {

        return service
            .findById(investigationId, authentication)
            .map(ResponseEntity::ok)
            .orElseGet(() ->
                ResponseEntity.notFound().build()
            );
    }
}
