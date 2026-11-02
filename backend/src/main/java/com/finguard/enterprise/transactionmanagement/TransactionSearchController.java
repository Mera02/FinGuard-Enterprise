
package com.finguard.enterprise.transactionmanagement;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.finguard.enterprise.transactionmanagement
    .JdbcTransactionReader.TransactionView;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionSearchController {

    private final TransactionSearchService service;

    public TransactionSearchController(
            TransactionSearchService service) {
        this.service = service;
    }

    @GetMapping("/search")
    @PreAuthorize("hasRole('FRAUD_ANALYST')")
    public List<TransactionView> search(
            @RequestParam(required = false) String account,
            @RequestParam(required = false) String currency,
            @RequestParam(required = false) String minAmount,
            @RequestParam(required = false) String maxAmount) {

        return service.search(
            account,
            currency,
            minAmount,
            maxAmount
        );
    }
}
