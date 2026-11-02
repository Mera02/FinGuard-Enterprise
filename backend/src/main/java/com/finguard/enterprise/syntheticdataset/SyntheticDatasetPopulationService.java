
package com.finguard.enterprise.syntheticdataset;

import com.finguard.enterprise.transactionmanagement.TransactionManagementService;
import com.finguard.enterprise.transactionmanagement.TransactionManagementService.CreateTransactionInput;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SyntheticDatasetPopulationService {

    private final SyntheticDatasetService datasetService;
    private final TransactionManagementService transactionService;
    private final JdbcClient jdbcClient;

    public SyntheticDatasetPopulationService(
            SyntheticDatasetService datasetService,
            TransactionManagementService transactionService,
            JdbcClient jdbcClient) {

        this.datasetService = datasetService;
        this.transactionService = transactionService;
        this.jdbcClient = jdbcClient;
    }

    public record PopulationResult(
        long seed,
        int createdCount,
        Instant startTimestamp,
        UUID firstTransactionId
    ) {}

    public static class DatasetAlreadyExistsException
            extends RuntimeException {

        public DatasetAlreadyExistsException() {
            super(
                "Dataset overlaps existing synthetic transactions"
            );
        }
    }

    @Transactional
    public PopulationResult populate(
            long seed,
            int count,
            Instant startTimestamp,
            UUID administratorId) {

        if (administratorId == null) {
            throw new IllegalArgumentException(
                "Administrator ID is required"
            );
        }

        // Generate and validate before writing anything.
        List<CreateTransactionInput> records =
            datasetService.prepare(
                seed,
                count,
                startTimestamp
            );

        // Serialize dataset-population operations.
        // This lock is released automatically at transaction end.
        jdbcClient.sql("""
            SELECT pg_advisory_xact_lock(43100, 26)
            """)
            .query((rs, rowNum) -> true)
            .single();

        List<String> sourceAccounts = records.stream()
            .map(CreateTransactionInput::sourceAccountIdentifier)
            .toList();

        // Reject overlapping generated records.
        boolean alreadyExists = jdbcClient.sql("""
            SELECT EXISTS (
                SELECT 1
                FROM finguard.synthetic_transaction
                WHERE source_account_identifier IN (:sources)
            )
            """)
            .param("sources", sourceAccounts)
            .query(Boolean.class)
            .single();

        if (alreadyExists) {
            throw new DatasetAlreadyExistsException();
        }

        UUID firstTransactionId = null;

        // All inserts participate in the same DB transaction.
        for (CreateTransactionInput record : records) {

            UUID createdId =
                transactionService.create(record);

            if (firstTransactionId == null) {
                firstTransactionId = createdId;
            }
        }

        // Audit event participates in the same transaction.
        // Audit failure rolls back the dataset inserts.
        jdbcClient.sql("""
            INSERT INTO finguard.audit_event (
                actor_user_id,
                event_type,
                occurred_at,
                resource_type,
                resource_identifier,
                outcome_code
            )
            VALUES (
                :actorId,
                'DATASET_POPULATED',
                CURRENT_TIMESTAMP,
                'SYNTHETIC_DATASET',
                :resourceIdentifier,
                'SUCCESS'
            )
            """)
            .param("actorId", administratorId)
            .param(
                "resourceIdentifier",
                "seed=" + seed
                + ";count=" + count
                + ";start=" + startTimestamp
            )
            .update();

        return new PopulationResult(
            seed,
            records.size(),
            startTimestamp,
            firstTransactionId
        );
    }
}
