
package com.finguard.enterprise.fraudevaluation;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition
    .ConditionalOnProperty;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
    name = "finguard.fraud-evaluation.scanner-enabled",
    havingValue = "true"
)
public class FraudEvaluationScanner {

    private static final Logger LOGGER =
        LoggerFactory.getLogger(
            FraudEvaluationScanner.class
        );

    private static final int BATCH_SIZE = 100;

    private final JdbcFraudEvaluationCandidateReader reader;
    private final FraudEvaluationProcessingService processor;

    // The scanner stops after an unexpected processing
    // failure. An operator must review the failure
    // before restarting it.
    //
    // This is runtime-only safety state, not a new
    // persistent transaction-processing status.
    private volatile boolean paused = false;

    public FraudEvaluationScanner(
            JdbcFraudEvaluationCandidateReader reader,
            FraudEvaluationProcessingService processor) {

        this.reader = reader;
        this.processor = processor;
    }

    @Scheduled(
        fixedDelayString =
            "${finguard.fraud-evaluation.fixed-delay-ms:60000}",
        initialDelayString =
            "${finguard.fraud-evaluation.initial-delay-ms:10000}"
    )
    public void scan() {

        if (paused) {
            return;
        }

        List<EvaluationCandidate> candidates;

        try {
            // Candidate discovery does not write anything.
            // Each transaction is subsequently claimed
            // with SELECT FOR UPDATE SKIP LOCKED.
            candidates = reader.findPendingCandidates(
                BATCH_SIZE
            );
        } catch (RuntimeException failure) {
            pauseScanner("Candidate discovery", failure);
            return;
        }

        if (candidates.isEmpty()) {
            LOGGER.debug(
                "No pending eligible fraud evaluations"
            );
            return;
        }

        int completed = 0;
        int skipped = 0;
        int alertsCreated = 0;

        for (EvaluationCandidate candidate : candidates) {

            try {
                var result =
                    processor.processPendingTransaction(
                        candidate.transactionId()
                    );

                if (result.isEmpty()) {
                    // Already evaluated or claimed by
                    // another concurrent scanner.
                    skipped++;
                    continue;
                }

                completed++;

                if (result.orElseThrow().alertId() != null) {
                    alertsCreated++;
                }

            } catch (RuntimeException failure) {

                // The processing service's transaction
                // has rolled back before control reaches
                // this catch block.
                //
                // Do not automatically retry an unknown
                // failure without recovery review.
                pauseScanner(
                    "Transaction " + candidate.transactionId(),
                    failure
                );

                LOGGER.error(
                    "Scanner paused. Completed earlier in this batch: {}. "
                        + "No automatic retry until reviewed and restarted.",
                    completed
                );

                return;
            }
        }

        LOGGER.info(
            "Fraud scan completed: candidates={}, "
                + "evaluations={}, alerts={}, skipped={}",
            candidates.size(),
            completed,
            alertsCreated,
            skipped
        );
    }

    private void pauseScanner(
            String operation,
            RuntimeException failure) {

        paused = true;

        LOGGER.error(
            "Fraud scanner paused after failure in {} "
                + "(exception type: {}). "
                + "Review the problem before restarting.",
            operation,
            failure.getClass().getSimpleName()
        );
    }
}
