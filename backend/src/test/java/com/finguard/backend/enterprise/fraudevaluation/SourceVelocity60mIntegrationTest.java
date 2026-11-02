
package com.finguard.enterprise.fraudevaluation;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
class SourceVelocity60mIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private JdbcSourceVelocityCounter counter;

    @Autowired
    private SourceVelocity60mRule rule;

    private static final Instant T =
        Instant.parse("2026-11-02T12:00:00Z");

    private UUID insert(
            String source,
            String currency,
            Instant timestamp) {

        UUID id = UUID.randomUUID();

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
                'SYNTH-VELOCITY-DEST',
                100.0000,
                :currency,
                :timestamp
            )
            """)
            .param("id", id)
            .param("source", source)
            .param("currency", currency)
            .param(
                "timestamp",
                OffsetDateTime.ofInstant(
                    timestamp,
                    ZoneOffset.UTC
                )
            )
            .update();

        return id;
    }

    private EvaluationCandidate candidate(
            UUID id,
            String source) {

        return new EvaluationCandidate(
            id,
            new BigDecimal("100.0000"),
            "BAM",
            T,
            source
        );
    }

    @Test
    void exactSixtyMinuteBoundaryIsExcluded() {

        String source =
            "SYNTH-VEL-" + UUID.randomUUID();

        // Exactly T - 60 minutes: excluded.
        insert(
            source,
            "BAM",
            T.minusSeconds(3600)
        );

        // One microsecond after the boundary: included.
        insert(
            source,
            "BAM",
            T.minusSeconds(3600).plusNanos(1000)
        );

        // Within the preceding 60 minutes: included.
        insert(
            source,
            "BAM",
            T.minusSeconds(30)
        );

        // Evaluated transaction at T: included.
        UUID evaluatedId = insert(
            source,
            "BAM",
            T
        );

        // Later than T: excluded.
        insert(
            source,
            "BAM",
            T.plusSeconds(1)
        );

        // Different source: excluded.
        insert(
            "SYNTH-OTHER-" + UUID.randomUUID(),
            "BAM",
            T.minusSeconds(15)
        );

        // Different currency: excluded.
        insert(
            source,
            "EUR",
            T.minusSeconds(10)
        );

        var evaluated = candidate(evaluatedId, source);

        long count = counter.count(evaluated);

        assertEquals(3L, count);

        var result = rule.evaluate(evaluated, count);

        assertTrue(result.triggered());
        assertEquals(
            new BigDecimal("30.0000"),
            result.scoreContribution()
        );
    }

    @Test
    void twoStoredTransactionsDoNotTriggerVelocity() {

        String source =
            "SYNTH-VEL-" + UUID.randomUUID();

        insert(
            source,
            "BAM",
            T.minusSeconds(60)
        );

        UUID evaluatedId = insert(
            source,
            "BAM",
            T
        );

        var evaluated = candidate(evaluatedId, source);

        long count = counter.count(evaluated);

        assertEquals(2L, count);

        var result = rule.evaluate(evaluated, count);

        assertFalse(result.triggered());
        assertEquals(
            new BigDecimal("0.0000"),
            result.scoreContribution()
        );
    }
}
