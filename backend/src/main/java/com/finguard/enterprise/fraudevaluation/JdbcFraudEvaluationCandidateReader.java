
package com.finguard.enterprise.fraudevaluation;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.finguard.enterprise.fraudevaluation
    .FraudEvaluationService.EvaluationCandidate;

@Repository
public class JdbcFraudEvaluationCandidateReader {

    private final JdbcClient jdbcClient;

    public JdbcFraudEvaluationCandidateReader(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<EvaluationCandidate> findPendingCandidates(
            int limit) {

        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException(
                "Candidate batch size must be between 1 and 100"
            );
        }

        return jdbcClient.sql("""
            SELECT
                t.id,
                t.amount,
                t.currency_code,
                t.transaction_timestamp,
                t.source_account_identifier
            FROM finguard.synthetic_transaction t
            WHERE t.currency_code = 'BAM'
              AND t.amount > 0
              AND t.transaction_timestamp IS NOT NULL
              AND t.source_account_identifier IS NOT NULL
              AND BTRIM(t.source_account_identifier) <> ''
              AND NOT EXISTS (
                  SELECT 1
                  FROM finguard.fraud_evaluation fe
                  WHERE fe.transaction_id = t.id
              )
            ORDER BY
                t.transaction_timestamp ASC,
                t.id ASC
            LIMIT :limit
            """)
            .param("limit", limit)
            .query((rs, rowNum) ->
                new EvaluationCandidate(
                    rs.getObject("id", UUID.class),
                    rs.getBigDecimal("amount"),
                    rs.getString("currency_code"),
                    rs.getObject(
                        "transaction_timestamp",
                        OffsetDateTime.class
                    ).toInstant(),
                    rs.getString("source_account_identifier")
                )
            )
            .list();
    }
}
