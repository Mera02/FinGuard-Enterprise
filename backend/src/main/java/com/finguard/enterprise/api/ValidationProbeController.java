
package com.finguard.enterprise.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/dev")
public class ValidationProbeController {

    public record ProbeRequest(
        @NotBlank(message = "Label is required")
        @Size(max = 60, message = "Maximum 60 characters")
        String label
    ) {}

    @PostMapping("/validate")
    public Map<String, String> validate(
            @Valid @RequestBody ProbeRequest request) {

        return Map.of(
            "status", "VALID",
            "label", request.label()
        );
    }
}
