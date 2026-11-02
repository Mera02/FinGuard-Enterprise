
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class FraudEvaluationCandidateIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JdbcFraudEvaluationCandidateReader reader;

    private UUID insertTransaction(
            String currency,
            BigDecimal amount,
            String source,
            int minute) {

        UUID id = UUID.randomUUID();

        OffsetDateTime timestamp =
            OffsetDateTime.of(
                1800, 1, 1, 0, minute, 0, 0,
                ZoneOffset.UTC
            );

        jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            )
            VALUES (
                :id,
                :source,
                'SYNTH-EVAL-DEST',
                :amount,
                :currency,
                :timestamp
            )
            """)
            .param("id", id)
            .param("source", source)
            .param("amount", amount)
            .param("currency", currency)
            .param("timestamp", timestamp)
            .update();

        return id;
    }

    @Test
    void postgresReturnsOnlyPendingEligibleTransactions() {

        // Eligible BAM transaction.
        UUID eligible = insertTransaction(
            "BAM",
            new BigDecimal("1250.50"),
            "SYNTH-EVAL-SOURCE",
            0
        );

        // Ineligible: currency EUR.
        UUID euro = insertTransaction(
            "EUR",
            new BigDecimal("1250.50"),
            "SYNTH-EVAL-SOURCE",
            1
        );

        // Ineligible: zero amount.
        UUID zero = insertTransaction(
            "BAM",
            BigDecimal.ZERO,
            "SYNTH-EVAL-SOURCE",
            2
        );

        // Ineligible: missing source account.
        UUID missingSource = insertTransaction(
            "BAM",
            new BigDecimal("500.00"),
            null,
            3
        );

        // Valid data, but already evaluated.
        UUID alreadyEvaluated = insertTransaction(
            "BAM",
            new BigDecimal("500.00"),
            "SYNTH-EVAL-SOURCE",
            4
        );

        jdbcClient.sql("""
            INSERT INTO finguard.fraud_evaluation (
                transaction_id,
                evaluated_at,
                risk_score,
                risk_category_code,
                risk_explanation
            )
            VALUES (
                :transactionId,
                CURRENT_TIMESTAMP,
                0.0000,
                'LOW',
                'Integration test fixture'
            )
            """)
            .param("transactionId", alreadyEvaluated)
            .update();

        List<UUID> candidateIds =
            reader.findPendingCandidates(100)
                .stream()
                .map(
                    FraudEvaluationService
                        .EvaluationCandidate::transactionId
                )
                .toList();

        // Eligible transaction must be selected.
        assertTrue(candidateIds.contains(eligible));

        // Ineligible transactions must be excluded.
        assertFalse(candidateIds.contains(euro));
        assertFalse(candidateIds.contains(zero));
        assertFalse(candidateIds.contains(missingSource));

        // Completed evaluation must not be selected.
        assertFalse(candidateIds.contains(alreadyEvaluated));

        // Invalid batch sizes must be rejected.
        assertThrows(
            IllegalArgumentException.class,
            () -> reader.findPendingCandidates(0)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> reader.findPendingCandidates(101)
        );
    }
}
