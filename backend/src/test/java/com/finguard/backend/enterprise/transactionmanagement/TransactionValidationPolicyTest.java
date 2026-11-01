
package com.finguard.enterprise.transactionmanagement;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionValidationPolicyTest {

    private final TransactionManagementService.TransactionWriter writer =
        mock(TransactionManagementService.TransactionWriter.class);

    private final TransactionManagementService service =
        new TransactionManagementService(writer);

    private TransactionManagementService.CreateTransactionInput input(
            String source,
            BigDecimal amount,
            String currency) {

        return new TransactionManagementService.CreateTransactionInput(
            source,
            "SYNTH-DEST-001",
            amount,
            currency,
            Instant.parse("2026-10-15T10:30:00Z")
        );
    }

    @Test
    void supportedCurrenciesAreAccepted() {
        for (String currency : new String[]{"BAM", "EUR", "USD"}) {
            assertTrue(service.validate(
                input(
                    "SYNTH-SOURCE-001",
                    new BigDecimal("100.00"),
                    currency
                )
            ).isEmpty());
        }
    }

    @Test
    void unsupportedCurrencyIsRejected() {
        var invalid = input(
            "SYNTH-SOURCE-001",
            new BigDecimal("100.00"),
            "GBP"
        );

        assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(invalid)
        );

        verifyNoInteractions(writer);
    }

    @Test
    void zeroAndNegativeAmountsAreAccepted() {
        assertTrue(service.validate(input(
            "SYNTH-SOURCE-001",
            BigDecimal.ZERO,
            "BAM"
        )).isEmpty());

        assertTrue(service.validate(input(
            "SYNTH-SOURCE-001",
            new BigDecimal("-50.00"),
            "EUR"
        )).isEmpty());
    }

    @Test
    void nonSyntheticAccountIsRejected() {
        var invalid = input(
            "REAL-ACCOUNT-123",
            new BigDecimal("100.00"),
            "BAM"
        );

        var exception = assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(invalid)
        );

        assertTrue(exception.getFieldErrors()
            .containsKey("sourceAccountIdentifier"));

        verifyNoInteractions(writer);
    }

    @Test
    void blankAccountIdentifierIsRejected() {
        var invalid = input(
            "   ",
            new BigDecimal("100.00"),
            "BAM"
        );

        assertThrows(
            TransactionManagementService.TransactionValidationException.class,
            () -> service.create(invalid)
        );

        verifyNoInteractions(writer);
    }
}
