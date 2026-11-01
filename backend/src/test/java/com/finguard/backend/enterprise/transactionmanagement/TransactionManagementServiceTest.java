
package com.finguard.enterprise.transactionmanagement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionManagementServiceTest {

    private TransactionManagementService.TransactionWriter writer;
    private TransactionManagementService service;

    @BeforeEach
    void setUp() {
        writer = mock(
            TransactionManagementService.TransactionWriter.class
        );

        service = new TransactionManagementService(writer);
    }

    private TransactionManagementService.CreateTransactionInput
    validInput() {

        return new TransactionManagementService.CreateTransactionInput(
            "SYNTH-SOURCE-001",
            "SYNTH-DEST-001",
            new BigDecimal("250.5000"),
            "BAM",
            Instant.parse("2026-10-15T10:30:00Z")
        );
    }

    @Test
    void validTransactionIsAccepted() {
        var input = validInput();
        UUID expectedId = UUID.randomUUID();

        when(writer.insert(input)).thenReturn(expectedId);

        UUID actualId = service.create(input);

        assertEquals(expectedId, actualId);
        verify(writer).insert(input);
    }

    @Test
    void missingRequestIsRejected() {
        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(null)
        );

        assertTrue(
            exception.getFieldErrors().containsKey("request")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void missingAmountIsRejected() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SOURCE-001",
                "DEST-001",
                null,
                "BAM",
                Instant.now()
            );

        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(input)
        );

        assertTrue(
            exception.getFieldErrors().containsKey("amount")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void blankCurrencyIsRejected() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SOURCE-001",
                "DEST-001",
                new BigDecimal("100.00"),
                "   ",
                Instant.now()
            );

        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(input)
        );

        assertTrue(
            exception.getFieldErrors().containsKey("currencyCode")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void missingTimestampIsRejected() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SOURCE-001",
                "DEST-001",
                new BigDecimal("100.00"),
                "BAM",
                null
            );

        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(input)
        );

        assertTrue(
            exception.getFieldErrors()
                .containsKey("transactionTimestamp")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void excessiveDecimalPlacesAreRejected() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SOURCE-001",
                "DEST-001",
                new BigDecimal("100.12345"),
                "BAM",
                Instant.now()
            );

        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(input)
        );

        assertTrue(
            exception.getFieldErrors().containsKey("amount")
        );

        verifyNoInteractions(writer);
    }

    @Test
    void amountOutsideDatabaseRangeIsRejected() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SOURCE-001",
                "DEST-001",
                new BigDecimal("10000000000000000"),
                "BAM",
                Instant.now()
            );

        assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(input)
        );

        verifyNoInteractions(writer);
    }

    @Test
    void maximumRepresentableAmountIsAccepted() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                "SYNTH-SOURCE-001",
                "SYNTH-DEST-001",
                new BigDecimal("9999999999999999.9999"),
                "BAM",
                Instant.now()
            );

        assertTrue(service.validate(input).isEmpty());
    }

    @Test
    void optionalAccountIdentifiersAreAccepted() {
        var input =
            new TransactionManagementService.CreateTransactionInput(
                null,
                null,
                new BigDecimal("50.0000"),
                "BAM",
                Instant.now()
            );

        assertTrue(service.validate(input).isEmpty());
    }


    
@Test
void nullCurrencyIsRejectedWithoutPersistence() {
    var input =
        new TransactionManagementService.CreateTransactionInput(
            "SYNTH-SOURCE-001",
            "SYNTH-DEST-001",
            new BigDecimal("100.00"),
            null,
            Instant.now()
        );

    var exception = assertThrows(
        TransactionManagementService.TransactionValidationException.class,
        () -> service.create(input)
    );

    assertTrue(
        exception.getFieldErrors().containsKey("currencyCode")
    );

    verifyNoInteractions(writer);
}

@Test
void negativeAmountOutsideDatabaseRangeIsRejected() {
    var input =
        new TransactionManagementService.CreateTransactionInput(
            "SYNTH-SOURCE-001",
            "SYNTH-DEST-001",
            new BigDecimal("-10000000000000000"),
            "BAM",
            Instant.now()
        );

    assertThrows(
        TransactionManagementService.TransactionValidationException.class,
        () -> service.create(input)
    );

    verifyNoInteractions(writer);
}

@Test
void representableTrailingZeroesAreAccepted() {
    var input =
        new TransactionManagementService.CreateTransactionInput(
            "SYNTH-SOURCE-001",
            "SYNTH-DEST-001",
            new BigDecimal("12.34000"),
            "BAM",
            Instant.now()
        );

    assertTrue(service.validate(input).isEmpty());
}


}
