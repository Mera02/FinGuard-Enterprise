
package com.finguard.enterprise.transactionmanagement;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionControllerTest {

    private TransactionManagementService service;
    private JdbcTransactionReader reader;
    private TransactionController controller;

    private final UUID transactionId =
        UUID.fromString(
            "92846801-2fb0-4014-82e3-548932470f2f"
        );

    @BeforeEach
    void setUp() {
        service = mock(TransactionManagementService.class);
        reader = mock(JdbcTransactionReader.class);

        controller = new TransactionController(
            service, reader
        );
    }

    private JdbcTransactionReader.TransactionView transaction() {
        return new JdbcTransactionReader.TransactionView(
            transactionId,
            "SYNTH-ACC-001",
            "SYNTH-ACC-002",
            "1250.5000",
            "BAM",
            Instant.parse("2026-10-15T10:30:00Z")
        );
    }

    @Test
    void transactionListIsReturned() {
        var expected = List.of(transaction());

        when(reader.findRecent()).thenReturn(expected);

        assertEquals(expected, controller.list());

        verify(reader).findRecent();
        verifyNoInteractions(service);
    }

    @Test
    void existingTransactionDetailsAreReturned() {
        var expected = transaction();

        when(reader.findById(transactionId))
            .thenReturn(Optional.of(expected));

        var actual = controller.details(transactionId);

        assertEquals(expected, actual);
        assertEquals(
            new BigDecimal("1250.5000"),
            new BigDecimal(actual.amount())
        );
    }

    @Test
    void missingTransactionReturns404() {
        when(reader.findById(transactionId))
            .thenReturn(Optional.empty());

        var exception = assertThrows(
            ResponseStatusException.class,
            () -> controller.details(transactionId)
        );

        assertEquals(
            HttpStatus.NOT_FOUND,
            exception.getStatusCode()
        );

        verifyNoInteractions(service);
    }
}
