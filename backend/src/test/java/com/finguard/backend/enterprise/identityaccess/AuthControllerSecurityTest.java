
package com.finguard.enterprise.identityaccess;

import com.finguard.enterprise.auditlogging.AuditLoggingService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.InOrder;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthControllerSecurityTest {

    private IdentityAccessService identityAccess;
    private AuditLoggingService auditLogging;
    private SecurityContextRepository contextRepository;
    private CsrfTokenRepository csrfRepository;

    private HttpServletRequest request;
    private HttpServletResponse response;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        identityAccess = mock(IdentityAccessService.class);
        auditLogging = mock(AuditLoggingService.class);
        contextRepository = mock(SecurityContextRepository.class);
        csrfRepository = mock(CsrfTokenRepository.class);

        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);

        controller = new AuthController(
            identityAccess,
            auditLogging,
            contextRepository,
            csrfRepository
        );
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void auditFailureMustPreventLogin() {
        UUID userId = UUID.randomUUID();

        when(identityAccess.verifyCredentials(
            "dev.analyst", "ValidPassword"
        )).thenReturn(Optional.of(
            new IdentityAccessService.VerifiedAccount(
                userId, "FRAUD_ANALYST"
            )
        ));

        doThrow(new IllegalStateException("Audit failure"))
            .when(auditLogging)
            .recordSuccessfulCredentialVerification(userId);

        assertThrows(IllegalStateException.class, () ->
            controller.login(
                new AuthController.LoginRequest(
                    "dev.analyst", "ValidPassword"
                ),
                request,
                response
            )
        );

        verify(request, never()).getSession(anyBoolean());
        verify(contextRepository, never())
            .saveContext(any(), any(), any());

        assertNull(
            SecurityContextHolder.getContext().getAuthentication()
        );
    }

    @Test
    void sessionPersistenceFailureMustInvalidateSession() {
        UUID userId = UUID.randomUUID();
        HttpSession session = mock(HttpSession.class);

        when(identityAccess.verifyCredentials(
            "dev.analyst", "ValidPassword"
        )).thenReturn(Optional.of(
            new IdentityAccessService.VerifiedAccount(
                userId, "FRAUD_ANALYST"
            )
        ));

        when(request.getSession(false)).thenReturn(session);
        when(request.changeSessionId())
            .thenReturn("rotated-session-id");

        doThrow(new IllegalStateException("Session failure"))
            .when(contextRepository)
            .saveContext(any(), eq(request), eq(response));

        assertThrows(IllegalStateException.class, () ->
            controller.login(
                new AuthController.LoginRequest(
                    "dev.analyst", "ValidPassword"
                ),
                request,
                response
            )
        );

        InOrder order = inOrder(
            auditLogging, contextRepository
        );

        order.verify(auditLogging)
            .recordSuccessfulCredentialVerification(userId);

        order.verify(contextRepository)
            .saveContext(any(), eq(request), eq(response));

        verify(session).invalidate();

        assertNull(
            SecurityContextHolder.getContext().getAuthentication()
        );
    }

    @Test
    void logoutMustSucceedEvenWhenAuditFails() {
        UUID userId = UUID.randomUUID();
        HttpSession session = mock(HttpSession.class);

        when(request.getSession(false)).thenReturn(session);

        var authentication =
            UsernamePasswordAuthenticationToken.authenticated(
                userId.toString(),
                null,
                List.of(new SimpleGrantedAuthority(
                    "ROLE_FRAUD_ANALYST"
                ))
            );

        SecurityContext context =
            SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        doThrow(new IllegalStateException("Audit failure"))
            .when(auditLogging)
            .recordLogout(userId);

        assertDoesNotThrow(() ->
            controller.logout(request, response)
        );

        verify(session).invalidate();
        verify(auditLogging).recordLogout(userId);

        assertNull(
            SecurityContextHolder.getContext().getAuthentication()
        );
    }
}
