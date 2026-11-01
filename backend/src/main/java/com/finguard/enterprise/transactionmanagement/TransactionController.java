
package com.finguard.enterprise.transactionmanagement;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.CreateTransactionInput;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionManagementService service;

    public TransactionController(
            TransactionManagementService service) {

        this.service = service;
    }

    public record CreatedTransactionResponse(UUID id) {}

    @PostMapping
    @PreAuthorize(
        "hasAnyRole('ADMINISTRATOR', 'FRAUD_ANALYST')"
    )
    public ResponseEntity<CreatedTransactionResponse> create(
            @RequestBody CreateTransactionInput input) {

        UUID transactionId = service.create(input);

        return ResponseEntity
            .created(
                URI.create(
                    "/api/v1/transactions/" + transactionId
                )
            )
            .body(
                new CreatedTransactionResponse(transactionId)
            );
    }
}
