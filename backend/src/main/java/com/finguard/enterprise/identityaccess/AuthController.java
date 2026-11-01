
package com.finguard.enterprise.identityaccess;

import com.finguard.enterprise.auditlogging.AuditLoggingService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final Logger log =
        LoggerFactory.getLogger(AuthController.class);

    private final IdentityAccessService identityAccess;
    private final AuditLoggingService auditLogging;
    private final SecurityContextRepository contextRepository;
    private final CsrfTokenRepository csrfRepository;

    public AuthController(
            IdentityAccessService identityAccess,
            AuditLoggingService auditLogging,
            SecurityContextRepository contextRepository,
            CsrfTokenRepository csrfRepository) {

        this.identityAccess = identityAccess;
        this.auditLogging = auditLogging;
        this.contextRepository = contextRepository;
        this.csrfRepository = csrfRepository;
    }

    public record LoginRequest(
        @NotBlank String loginIdentifier,
        @NotBlank String password
    ) {}

    public record AccountResponse(
        UUID userId,
        String role
    ) {}

    @PostMapping("/login")
    public AccountResponse login(
            @Valid @RequestBody LoginRequest body,
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication current =
            SecurityContextHolder.getContext().getAuthentication();

        if (current != null && current.isAuthenticated()
                && !(current instanceof AnonymousAuthenticationToken)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT, "Already authenticated");
        }

        var account = identityAccess.verifyCredentials(
            body.loginIdentifier(), body.password());

        if (account.isEmpty()) {
            auditLogging.recordFailedCredentialVerification();
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        var verified = account.get();

        // Mandatory audit must commit BEFORE session access.
        auditLogging.recordSuccessfulCredentialVerification(
            verified.id()
        );

        try {
            HttpSession existing = request.getSession(false);

            if (existing != null) {
                request.changeSessionId();
            } else {
                request.getSession(true);
            }

            var authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                    verified.id().toString(),
                    null,
                    List.of(new SimpleGrantedAuthority(
                        "ROLE_" + verified.roleCode()
                    ))
                );

            SecurityContext context =
                SecurityContextHolder.createEmptyContext();

            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);

            contextRepository.saveContext(
                context, request, response
            );

            // Force client to obtain a fresh CSRF token.
            csrfRepository.saveToken(null, request, response);

            return new AccountResponse(
                verified.id(), verified.roleCode()
            );

        } catch (RuntimeException ex) {
            SecurityContextHolder.clearContext();

            HttpSession session = request.getSession(false);
            if (session != null) {
                try {
                    session.invalidate();
                } catch (IllegalStateException ignored) {
                    // Session already invalidated.
                }
            }

            throw ex;
        }
    }

    @GetMapping("/me")
    public AccountResponse me(Authentication authentication) {
        String role = authentication.getAuthorities().stream()
            .findFirst()
            .orElseThrow()
            .getAuthority()
            .replaceFirst("^ROLE_", "");

        return new AccountResponse(
            UUID.fromString(authentication.getName()),
            role
        );
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication authentication =
            SecurityContextHolder.getContext().getAuthentication();

        new SecurityContextLogoutHandler().logout(
            request, response, authentication
        );

        csrfRepository.saveToken(null, request, response);

        // Audit failure must never prevent logout.
        try {
            if (authentication != null) {
                auditLogging.recordLogout(
                    UUID.fromString(authentication.getName())
                );
            }
        } catch (RuntimeException ex) {
            log.warn("Logout audit recording failed");
        }
    }
}
