
package com.finguard.enterprise.investigationmanagement;

import com.finguard.enterprise.investigationmanagement
    .InvestigationDecisionHistoryService.DecisionHistoryEntry;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/investigations")
public class InvestigationDecisionHistoryController {

    private final InvestigationDecisionHistoryService service;

    public InvestigationDecisionHistoryController(
            InvestigationDecisionHistoryService service) {
        this.service = service;
    }

    @GetMapping("/{investigationId}/decision-history")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public List<DecisionHistoryEntry> history(
            @PathVariable UUID investigationId,
            Authentication authentication) {

        return service.findHistory(
            investigationId,
            authentication
        );
    }
}
