
package com.finguard.enterprise.transactionmanagement;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.CreateTransactionInput;
import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.TransactionWriter;

@Repository
public class JdbcTransactionWriter
        implements TransactionWriter {

    private final JdbcClient jdbcClient;

    public JdbcTransactionWriter(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public UUID insert(CreateTransactionInput input) {

        return jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            )
            VALUES (
                :sourceAccount,
                :destinationAccount,
                :amount,
                :currency,
                :transactionTimestamp
            )
            RETURNING id
            """)
            .param(
                "sourceAccount",
                input.sourceAccountIdentifier()
            )
            .param(
                "destinationAccount",
                input.destinationAccountIdentifier()
            )
            .param(
                "amount",
                input.amount()
            )
            .param(
                "currency",
                input.currencyCode()
            )
            .param(
                "transactionTimestamp",
                OffsetDateTime.ofInstant(
                    input.transactionTimestamp(),
                    ZoneOffset.UTC
                )
            )
            .query(UUID.class)
            .single();
    }
}
