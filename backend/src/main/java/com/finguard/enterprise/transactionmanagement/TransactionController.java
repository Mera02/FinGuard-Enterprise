
package com.finguard.enterprise.transactionmanagement;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.CreateTransactionInput;
import com.finguard.enterprise.transactionmanagement
    .JdbcTransactionReader.TransactionView;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionManagementService service;
    private final JdbcTransactionReader reader;

    public TransactionController(
            TransactionManagementService service,
            JdbcTransactionReader reader) {

        this.service = service;
        this.reader = reader;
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

    @GetMapping
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public List<TransactionView> list() {
        return reader.findRecent();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public TransactionView details(@PathVariable UUID id) {

        return reader.findById(id)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Transaction not found"
                )
            );
    }
}
