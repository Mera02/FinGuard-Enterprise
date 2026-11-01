
package com.finguard.enterprise.transactionmanagement;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;


@Service
public class TransactionManagementService {

    private static final BigDecimal MAX_ABSOLUTE_AMOUNT =
        new BigDecimal("10000000000000000");

    private static final Set<String> SUPPORTED_CURRENCIES =
        Set.of("BAM", "EUR", "USD");

    private static final Pattern SYNTHETIC_ACCOUNT =
        Pattern.compile(
            "SYNTH-[A-Z0-9]+(?:-[A-Z0-9]+)*"
        );

    private final TransactionWriter writer;

    public TransactionManagementService(TransactionWriter writer) {
        this.writer = writer;
    }

    public record CreateTransactionInput(
        String sourceAccountIdentifier,
        String destinationAccountIdentifier,
        BigDecimal amount,
        String currencyCode,
        Instant transactionTimestamp
    ) {}

    @FunctionalInterface
    public interface TransactionWriter {
        UUID insert(CreateTransactionInput input);
    }

    public static class TransactionValidationException
            extends RuntimeException {

        private final Map<String, String> fieldErrors;

        public TransactionValidationException(
                Map<String, String> fieldErrors) {

            super("Invalid transaction input");
            this.fieldErrors = Map.copyOf(fieldErrors);
        }

        public Map<String, String> getFieldErrors() {
            return fieldErrors;
        }
    }

    public UUID create(CreateTransactionInput input) {

        Map<String, String> errors = validate(input);

        if (!errors.isEmpty()) {
            throw new TransactionValidationException(errors);
        }

        return writer.insert(input);
    }

    public Map<String, String> validate(
            CreateTransactionInput input) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (input == null) {
            errors.put(
                "request",
                "Transaction input is required"
            );
            return errors;
        }

        // Amount validation
        if (input.amount() == null) {
            errors.put(
                "amount",
                "Amount is required"
            );
        } else {
            BigDecimal amount = input.amount();

            if (amount.stripTrailingZeros().scale() > 4) {
                errors.put(
                    "amount",
                    "Amount cannot exceed 4 decimal places"
                );
            }

            if (amount.abs()
                    .compareTo(MAX_ABSOLUTE_AMOUNT) >= 0) {
                errors.put(
                    "amount",
                    "Amount exceeds supported database range"
                );
            }
        }

        // Currency validation
        if (input.currencyCode() == null ||
                input.currencyCode().isBlank()) {

            errors.put(
                "currencyCode",
                "Currency code is required"
            );

        } else if (!SUPPORTED_CURRENCIES.contains(
                input.currencyCode())) {

            errors.put(
                "currencyCode",
                "Supported currencies: BAM, EUR, USD"
            );
        }

        // Timestamp validation
        if (input.transactionTimestamp() == null) {
            errors.put(
                "transactionTimestamp",
                "Transaction timestamp is required"
            );
        }

        // Optional synthetic account identifiers
        validateAccountIdentifier(
            input.sourceAccountIdentifier(),
            "sourceAccountIdentifier",
            errors
        );

        validateAccountIdentifier(
            input.destinationAccountIdentifier(),
            "destinationAccountIdentifier",
            errors
        );

        return errors;
    }

    private void validateAccountIdentifier(
            String identifier,
            String field,
            Map<String, String> errors) {

        // Null is permitted for an optional identifier.
        if (identifier == null) {
            return;
        }

        if (!SYNTHETIC_ACCOUNT.matcher(identifier).matches()) {
            errors.put(
                field,
                "Use a synthetic identifier such as SYNTH-ACC-001"
            );
        }
    }
}
