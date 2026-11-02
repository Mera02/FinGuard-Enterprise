
package com.finguard.enterprise.syntheticdataset;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService;
import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.CreateTransactionInput;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import org.springframework.stereotype.Service;

@Service
public class SyntheticDatasetService {

    private static final int MAX_BATCH_SIZE = 100;

    private static final String[] CURRENCIES = {
        "BAM", "EUR", "USD"
    };

    private final TransactionManagementService transactionService;

    public SyntheticDatasetService(
            TransactionManagementService transactionService) {
        this.transactionService = transactionService;
    }

    public List<CreateTransactionInput> prepare(
            long seed,
            int count,
            Instant startTimestamp) {

        if (count < 1 || count > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException(
                "Dataset count must be between 1 and 100"
            );
        }

        if (startTimestamp == null) {
            throw new IllegalArgumentException(
                "Start timestamp is required"
            );
        }

        Random random = new Random(seed);

        String seedLabel = Long.toUnsignedString(seed, 36)
            .toUpperCase(Locale.ROOT);

        List<CreateTransactionInput> records =
            new ArrayList<>();

        for (int i = 0; i < count; i++) {

            String source = String.format(
                Locale.ROOT,
                "SYNTH-DS-%s-SRC-%04d",
                seedLabel,
                i + 1
            );

            String destination = String.format(
                Locale.ROOT,
                "SYNTH-DS-%s-DST-%04d",
                seedLabel,
                i + 1
            );

            // Integer minor units avoid floating-point errors.
            int minorUnits = 1 + random.nextInt(500_000);

            BigDecimal amount = BigDecimal.valueOf(
                minorUnits, 2
            );

            String currency = CURRENCIES[
                i % CURRENCIES.length
            ];

            Instant timestamp = startTimestamp.plusSeconds(
                i * 60L
            );

            records.add(
                new CreateTransactionInput(
                    source,
                    destination,
                    amount,
                    currency,
                    timestamp
                )
            );
        }

        return validateDataset(records);
    }

    public List<CreateTransactionInput> validateDataset(
            List<CreateTransactionInput> records) {

        if (records == null || records.isEmpty()) {
            throw new IllegalArgumentException(
                "Dataset must contain at least one record"
            );
        }

        Map<Integer, Map<String, String>> errors =
            new LinkedHashMap<>();

        for (int i = 0; i < records.size(); i++) {

            Map<String, String> validationErrors =
                transactionService.validate(records.get(i));

            if (!validationErrors.isEmpty()) {
                // Use 1-based record numbers for feedback.
                errors.put(
                    i + 1,
                    Map.copyOf(validationErrors)
                );
            }
        }

        if (!errors.isEmpty()) {
            throw new InvalidDatasetException(errors);
        }

        return List.copyOf(records);
    }

    public static class InvalidDatasetException
            extends RuntimeException {

        private final Map<Integer, Map<String, String>> errors;

        public InvalidDatasetException(
                Map<Integer, Map<String, String>> errors) {

            super("Dataset contains invalid records");

            this.errors = Map.copyOf(errors);
        }

        public Map<Integer, Map<String, String>> getErrors() {
            return errors;
        }
    }
}
