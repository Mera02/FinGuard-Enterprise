
package com.finguard.enterprise.syntheticdataset;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/datasets")
public class SyntheticDatasetController {

    private final SyntheticDatasetPopulationService service;

    public SyntheticDatasetController(
            SyntheticDatasetPopulationService service) {
        this.service = service;
    }

    public record PopulationRequest(
        @NotNull Long seed,
        @NotNull @Min(1) @Max(100) Integer count,
        @NotNull Instant startTimestamp
    ) {}

    @PostMapping("/populate")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public SyntheticDatasetPopulationService.PopulationResult populate(
            @Valid @RequestBody PopulationRequest request,
            Authentication authentication) {

        UUID administratorId =
            UUID.fromString(authentication.getName());

        return service.populate(
            request.seed(),
            request.count(),
            request.startTimestamp(),
            administratorId
        );
    }
}
