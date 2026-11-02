
package com.finguard.enterprise.fraudevaluation;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

@Repository
public class JdbcSourceVelocityCounter {

    private final JdbcClient jdbcClient;

    public JdbcSourceVelocityCounter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public long count(EvaluationCandidate candidate) {

        if (candidate == null ||
                candidate.transactionTimestamp() == null ||
                candidate.sourceAccountIdentifier() == null ||
                candidate.sourceAccountIdentifier().isBlank()) {

            throw new IllegalArgumentException(
                "A valid evaluation candidate is required"
            );
        }

        OffsetDateTime transactionTime =
            OffsetDateTime.ofInstant(
                candidate.transactionTimestamp(),
                ZoneOffset.UTC
            );

        OffsetDateTime windowStart =
            transactionTime.minusMinutes(60);

        return jdbcClient.sql("""
            SELECT COUNT(DISTINCT id)
            FROM finguard.synthetic_transaction
            WHERE source_account_identifier = :source
              AND currency_code = 'BAM'
              AND transaction_timestamp > :windowStart
              AND transaction_timestamp <= :transactionTime
            """)
            .param(
                "source",
                candidate.sourceAccountIdentifier()
            )
            .param("windowStart", windowStart)
            .param("transactionTime", transactionTime)
            .query(Long.class)
            .single();
    }
}
