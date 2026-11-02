
package com.finguard.enterprise.transactionmanagement;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionSearchServiceTest {

    private JdbcTransactionSearchRepository repository;
    private TransactionSearchService service;

    @BeforeEach
    void setUp() {
        repository = mock(JdbcTransactionSearchRepository.class);
        service = new TransactionSearchService(repository);
    }

    @Test
    void searchWithoutFiltersIsAccepted() {
        var criteria = new TransactionSearchService.Criteria(
            null, null, null, null
        );

        when(repository.search(criteria)).thenReturn(List.of());

        assertTrue(
            service.search(null, null, null, null).isEmpty()
        );

        verify(repository).search(criteria);
    }

    @Test
    void accountSearchIsAccepted() {
        service.search("SYNTH-ACC-001", null, null, null);

        verify(repository).search(
            new TransactionSearchService.Criteria(
                "SYNTH-ACC-001", null, null, null
            )
        );
    }

    @Test
    void lowercaseCurrencyIsNormalized() {
        service.search(null, "bam", null, null);

        verify(repository).search(
            new TransactionSearchService.Criteria(
                null, "BAM", null, null
            )
        );
    }

    @Test
    void validAmountRangeIsAccepted() {
        service.search(null, "EUR", "100.50", "500.00");

        verify(repository).search(
            new TransactionSearchService.Criteria(
                null,
                "EUR",
                new BigDecimal("100.50"),
                new BigDecimal("500.00")
            )
        );
    }

    @Test
    void unsupportedCurrencyIsRejected() {
        assertThrows(
            TransactionSearchService.InvalidSearchException.class,
            () -> service.search(null, "GBP", null, null)
        );

        verifyNoInteractions(repository);
    }

    @Test
    void invalidAccountSearchIsRejected() {
        assertThrows(
            TransactionSearchService.InvalidSearchException.class,
            () -> service.search("ACC_%", null, null, null)
        );

        verifyNoInteractions(repository);
    }

    @Test
    void invalidAmountIsRejected() {
        assertThrows(
            TransactionSearchService.InvalidSearchException.class,
            () -> service.search(null, null, "12.12345", null)
        );

        verifyNoInteractions(repository);
    }

    @Test
    void reversedAmountRangeIsRejected() {
        assertThrows(
            TransactionSearchService.InvalidSearchException.class,
            () -> service.search(null, null, "500", "100")
        );

        verifyNoInteractions(repository);
    }

    @Test
    void oversizedAmountIsRejected() {
        assertThrows(
            TransactionSearchService.InvalidSearchException.class,
            () -> service.search(
                null, null, "10000000000000000", null
            )
        );

        verifyNoInteractions(repository);
    }

    @Test
    void emptySearchResultIsSupported() {
        var criteria = new TransactionSearchService.Criteria(
            "NO-MATCH", "USD", null, null
        );

        when(repository.search(criteria)).thenReturn(List.of());

        assertEquals(
            List.of(),
            service.search("NO-MATCH", "USD", null, null)
        );
    }
}
