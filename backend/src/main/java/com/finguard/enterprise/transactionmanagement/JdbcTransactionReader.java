
package com.finguard.enterprise.transactionmanagement;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcTransactionReader {

    private final JdbcClient jdbcClient;

    public JdbcTransactionReader(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public record TransactionView(
        UUID id,
        String sourceAccountIdentifier,
        String destinationAccountIdentifier,
        String amount,
        String currencyCode,
        Instant transactionTimestamp
    ) {}

    public List<TransactionView> findRecent() {
        return jdbcClient.sql("""
            SELECT
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            FROM finguard.synthetic_transaction
            ORDER BY transaction_timestamp DESC, id DESC
            LIMIT 100
            """)
            .query((rs, rowNum) -> mapRow(rs))
            .list();
    }

    public Optional<TransactionView> findById(UUID id) {
        return jdbcClient.sql("""
            SELECT
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            FROM finguard.synthetic_transaction
            WHERE id = :id
            """)
            .param("id", id)
            .query((rs, rowNum) -> mapRow(rs))
            .optional();
    }

    private static TransactionView mapRow(ResultSet rs)
            throws SQLException {

        return new TransactionView(
            rs.getObject("id", UUID.class),
            rs.getString("source_account_identifier"),
            rs.getString("destination_account_identifier"),
            rs.getBigDecimal("amount").toPlainString(),
            rs.getString("currency_code"),
            rs.getObject(
                "transaction_timestamp",
                OffsetDateTime.class
            ).toInstant()
        );
    }
}
