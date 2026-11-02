
package com.finguard.enterprise.syntheticdataset;

import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService;
import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.CreateTransactionInput;
import com.finguard.enterprise.transactionmanagement
    .TransactionManagementService.TransactionWriter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SyntheticDatasetServiceTest {

    private TransactionWriter writer;
    private SyntheticDatasetService service;

    private static final Instant START =
        Instant.parse("2026-01-01T10:00:00Z");

    @BeforeEach
    void setUp() {
        writer = mock(TransactionWriter.class);

        TransactionManagementService transactionService =
            new TransactionManagementService(writer);

        service = new SyntheticDatasetService(
            transactionService
        );
    }

    @Test
    void sameSeedProducesIdenticalDataset() {
        var first = service.prepare(42L, 20, START);
        var second = service.prepare(42L, 20, START);

        assertEquals(first, second);
        assertEquals(20, first.size());

        verifyNoInteractions(writer);
    }

    @Test
    void differentSeedsProduceDifferentDatasets() {
        var first = service.prepare(42L, 10, START);
        var second = service.prepare(99L, 10, START);

        assertNotEquals(first, second);

        verifyNoInteractions(writer);
    }

    @Test
    void generatedRecordsPassTransactionValidation() {
        var dataset = service.prepare(42L, 30, START);

        assertEquals(30, dataset.size());

        assertEquals(
            START,
            dataset.get(0).transactionTimestamp()
        );

        assertEquals(
            START.plusSeconds(60),
            dataset.get(1).transactionTimestamp()
        );

        for (CreateTransactionInput record : dataset) {
            assertNotNull(record.amount());
            assertNotNull(record.currencyCode());
            assertTrue(
                record.sourceAccountIdentifier()
                    .startsWith("SYNTH-")
            );
        }

        verifyNoInteractions(writer);
    }

    @Test
    void invalidRecordIsRejectedWithoutPersistence() {
        var valid = service.prepare(42L, 1, START).get(0);

        var invalid = new CreateTransactionInput(
            "REAL-ACCOUNT-001",
            "SYNTH-DEST-001",
            new BigDecimal("100.00"),
            "GBP",
            START
        );

        var exception = assertThrows(
            SyntheticDatasetService.InvalidDatasetException.class,
            () -> service.validateDataset(
                List.of(valid, invalid)
            )
        );

        assertTrue(
            exception.getErrors().containsKey(2)
        );

        assertTrue(
            exception.getErrors().get(2)
                .containsKey("currencyCode")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void missingRecordIsRejected() {
        var dataset = Arrays.<CreateTransactionInput>asList(
            service.prepare(42L, 1, START).get(0),
            null
        );

        var exception = assertThrows(
            SyntheticDatasetService.InvalidDatasetException.class,
            () -> service.validateDataset(dataset)
        );

        assertTrue(
            exception.getErrors().containsKey(2)
        );

        verifyNoInteractions(writer);
    }

    @Test
    void emptyDatasetIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.validateDataset(List.of())
        );

        verifyNoInteractions(writer);
    }

    @Test
    void invalidBatchSizeIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.prepare(42L, 0, START)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.prepare(42L, 101, START)
        );

        verifyNoInteractions(writer);
    }

    @Test
    void missingStartTimestampIsRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> service.prepare(42L, 10, null)
        );

        verifyNoInteractions(writer);
    }
}
