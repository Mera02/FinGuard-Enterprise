
package com.finguard.enterprise.fraudevaluation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

@Service
public class FraudEvaluationService {

    private final JdbcFraudEvaluationCandidateReader reader;

    public FraudEvaluationService(
            JdbcFraudEvaluationCandidateReader reader) {
        this.reader = reader;
    }

    public record EvaluationCandidate(
        UUID transactionId,
        BigDecimal amount,
        String currencyCode,
        Instant transactionTimestamp,
        String sourceAccountIdentifier
    ) {}

    public enum Eligibility {
        ELIGIBLE,
        MISSING_TRANSACTION_ID,
        UNSUPPORTED_CURRENCY,
        MISSING_AMOUNT,
        NON_POSITIVE_AMOUNT,
        MISSING_TIMESTAMP,
        MISSING_SOURCE
    }

    public record ScanSummary(
        int candidatesLoaded,
        int handedOff,
        int skipped
    ) {}

    @FunctionalInterface
    public interface EvaluationProcessor {
        void process(EvaluationCandidate candidate);
    }

    public Eligibility checkEligibility(
            EvaluationCandidate candidate) {

        if (candidate == null ||
                candidate.transactionId() == null) {
            return Eligibility.MISSING_TRANSACTION_ID;
        }

        if (!"BAM".equals(candidate.currencyCode())) {
            return Eligibility.UNSUPPORTED_CURRENCY;
        }

        if (candidate.amount() == null) {
            return Eligibility.MISSING_AMOUNT;
        }

        if (candidate.amount()
                .compareTo(BigDecimal.ZERO) <= 0) {
            return Eligibility.NON_POSITIVE_AMOUNT;
        }

        if (candidate.transactionTimestamp() == null) {
            return Eligibility.MISSING_TIMESTAMP;
        }

        if (candidate.sourceAccountIdentifier() == null ||
                candidate.sourceAccountIdentifier().isBlank()) {
            return Eligibility.MISSING_SOURCE;
        }

        return Eligibility.ELIGIBLE;
    }

    /**
     * Coordination entry point for a future internal scanner.
     *
     * This method is NOT scheduled automatically.
     * The processor will be implemented in later tasks.
     *
     * Handed-off does NOT mean evaluation completed
     * or persisted.
     */
    public ScanSummary coordinateBatch(
            int limit,
            EvaluationProcessor processor) {

        Objects.requireNonNull(
            processor,
            "Evaluation processor is required"
        );

        List<EvaluationCandidate> candidates =
            reader.findPendingCandidates(limit);

        int handedOff = 0;
        int skipped = 0;

        for (EvaluationCandidate candidate : candidates) {

            Eligibility eligibility =
                checkEligibility(candidate);

            if (eligibility != Eligibility.ELIGIBLE) {
                skipped++;
                continue;
            }

            // Processing failure must propagate.
            // Never report successful completion here.
            processor.process(candidate);

            handedOff++;
        }

        return new ScanSummary(
            candidates.size(),
            handedOff,
            skipped
        );
    }
}
