
package com.finguard.enterprise.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;

class ApiExceptionHandlerSecurityTest {

    @Test
    void accessDeniedReturns403WithoutLeakingDetails() {

        ApiExceptionHandler handler =
            new ApiExceptionHandler();

        var response = handler.accessDenied(
            new AccessDeniedException(
                "Sensitive internal authorization information"
            )
        );

        assertEquals(
            HttpStatus.FORBIDDEN,
            response.getStatusCode()
        );

        var body = response.getBody();

        assertNotNull(body);
        assertEquals("FORBIDDEN", body.code());
        assertEquals("Access denied", body.message());
        assertTrue(body.fieldErrors().isEmpty());

        assertFalse(
            body.toString().contains(
                "Sensitive internal authorization information"
            )
        );

        assertNotNull(
            response.getHeaders().getFirst("X-Request-Id")
        );
    }
}
