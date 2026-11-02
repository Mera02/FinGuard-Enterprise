
package com.finguard.enterprise.transactionmanagement;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.finguard.enterprise.transactionmanagement
    .JdbcTransactionReader.TransactionView;
import com.finguard.enterprise.transactionmanagement
    .TransactionSearchService.Criteria;

@Repository
public class JdbcTransactionSearchRepository {

    private final JdbcClient jdbcClient;

    public JdbcTransactionSearchRepository(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<TransactionView> search(Criteria criteria) {

        StringBuilder sql = new StringBuilder("""
            SELECT
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            FROM finguard.synthetic_transaction
            WHERE 1 = 1
            """);

        Map<String, Object> params = new LinkedHashMap<>();

        if (criteria.account() != null) {
            sql.append("""
                AND (
                    POSITION(
                        LOWER(:account)
                        IN LOWER(COALESCE(source_account_identifier, ''))
                    ) > 0
                    OR POSITION(
                        LOWER(:account)
                        IN LOWER(COALESCE(destination_account_identifier, ''))
                    ) > 0
                )
                """);

            params.put("account", criteria.account());
        }

        if (criteria.currency() != null) {
            sql.append("""
                AND currency_code = :currency
                """);

            params.put("currency", criteria.currency());
        }

        if (criteria.minAmount() != null) {
            sql.append("""
                AND amount >= :minAmount
                """);

            params.put("minAmount", criteria.minAmount());
        }

        if (criteria.maxAmount() != null) {
            sql.append("""
                AND amount <= :maxAmount
                """);

            params.put("maxAmount", criteria.maxAmount());
        }

        sql.append("""
            ORDER BY transaction_timestamp DESC, id DESC
            LIMIT 100
            """);

        return jdbcClient.sql(sql.toString())
            .params(params)
            .query((rs, rowNum) -> new TransactionView(
                rs.getObject("id", UUID.class),
                rs.getString("source_account_identifier"),
                rs.getString("destination_account_identifier"),
                rs.getBigDecimal("amount").toPlainString(),
                rs.getString("currency_code"),
                rs.getObject(
                    "transaction_timestamp",
                    OffsetDateTime.class
                ).toInstant()
            ))
            .list();
    }
}
