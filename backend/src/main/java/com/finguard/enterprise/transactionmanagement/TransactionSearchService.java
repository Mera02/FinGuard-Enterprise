
package com.finguard.enterprise.transactionmanagement;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.finguard.enterprise.transactionmanagement
    .JdbcTransactionReader.TransactionView;

@Service
public class TransactionSearchService {

    private static final Set<String> CURRENCIES =
        Set.of("BAM", "EUR", "USD");

    private static final BigDecimal MAX_AMOUNT =
        new BigDecimal("10000000000000000");

    private final JdbcTransactionSearchRepository repository;

    public TransactionSearchService(
            JdbcTransactionSearchRepository repository) {
        this.repository = repository;
    }

    public record Criteria(
        String account,
        String currency,
        BigDecimal minAmount,
        BigDecimal maxAmount
    ) {}

    public static class InvalidSearchException
            extends RuntimeException {

        private final Map<String, String> fieldErrors;

        public InvalidSearchException(
                String field,
                String message) {

            super("Invalid transaction search criteria");
            this.fieldErrors = Map.of(field, message);
        }

        public Map<String, String> getFieldErrors() {
            return fieldErrors;
        }
    }

    public List<TransactionView> search(
            String account,
            String currency,
            String minAmount,
            String maxAmount) {

        String normalizedAccount = normalizeAccount(account);
        String normalizedCurrency = normalizeCurrency(currency);

        BigDecimal min = parseAmount(minAmount, "minAmount");
        BigDecimal max = parseAmount(maxAmount, "maxAmount");

        if (min != null && max != null &&
                min.compareTo(max) > 0) {

            throw new InvalidSearchException(
                "minAmount",
                "Minimum amount cannot exceed maximum amount"
            );
        }

        return repository.search(
            new Criteria(
                normalizedAccount,
                normalizedCurrency,
                min,
                max
            )
        );
    }

    private String normalizeAccount(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (!normalized.matches("[A-Za-z0-9-]{1,80}")) {
            throw new InvalidSearchException(
                "account",
                "Account search must contain 1-80 letters, numbers or hyphens"
            );
        }

        return normalized;
    }

    private String normalizeCurrency(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized =
            value.trim().toUpperCase(Locale.ROOT);

        if (!CURRENCIES.contains(normalized)) {
            throw new InvalidSearchException(
                "currency",
                "Supported currencies: BAM, EUR, USD"
            );
        }

        return normalized;
    }

    private BigDecimal parseAmount(
            String value,
            String field) {

        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim();

        if (!normalized.matches(
                "-?\\d{1,16}(?:\\.\\d{1,4})?")) {

            throw new InvalidSearchException(
                field,
                "Enter a decimal amount with at most 4 decimal places"
            );
        }

        BigDecimal parsed = new BigDecimal(normalized);

        if (parsed.abs().compareTo(MAX_AMOUNT) >= 0) {
            throw new InvalidSearchException(
                field,
                "Amount exceeds supported database range"
            );
        }

        return parsed;
    }
}
