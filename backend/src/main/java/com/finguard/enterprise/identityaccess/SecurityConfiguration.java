
package com.finguard.enterprise.identityaccess;

import com.finguard.enterprise.auditlogging.AuditLoggingService;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

    private static final Logger LOGGER =
        LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityContextRepository contextRepository,
            CsrfTokenRepository csrfRepository,
            AuditLoggingService auditLoggingService)
            throws Exception {

        http
            .securityContext(context ->
                context.securityContextRepository(
                    contextRepository
                )
            )

            .authorizeHttpRequests(auth -> auth

                // Error dispatch
                .dispatcherTypeMatchers(
                    DispatcherType.ERROR
                ).permitAll()

                // Public endpoints
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/health",
                    "/api/v1/auth/csrf"
                ).permitAll()

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/login"
                ).permitAll()

                // Authenticated session operations
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/auth/me"
                ).authenticated()

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/logout"
                ).authenticated()

                // Transaction creation
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/transactions"
                ).hasAnyRole(
                    "ADMINISTRATOR",
                    "FRAUD_ANALYST"
                )

                // Transaction reading and evaluation
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/transactions",
                    "/api/v1/transactions/{id}",
                    "/api/v1/transactions/{id}/evaluation"
                ).hasRole("FRAUD_ANALYST")

                // Transaction search
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/transactions/search"
                ).hasRole("FRAUD_ANALYST")

                // Fraud evaluation results
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/evaluations",
                    "/api/v1/evaluations/*"
                ).hasRole("FRAUD_ANALYST")

                // Fraud alert reading
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/alerts",
                    "/api/v1/alerts/{id}",
                    "/api/v1/alerts/*"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Fraud alert search
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/alerts/search"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Fraud alert status changes
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/alerts/{id}/status",
                    "/api/v1/alerts/*/status"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Investigation creation
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/alerts/{id}/investigations",
                    "/api/v1/investigations"
                ).hasRole("FRAUD_ANALYST")

                // Investigation reading
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations",
                    "/api/v1/investigations/{id}",
                    "/api/v1/investigations/*"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Investigation notes - reading
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations/*/notes"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Investigation notes - creation
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/investigations/{id}/notes",
                    "/api/v1/investigations/*/notes"
                ).hasRole("FRAUD_ANALYST")

                // Investigation status transitions
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/investigations/{id}/status",
                    "/api/v1/investigations/*/status"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Supervisor-only decision history
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations/{id}/history",
                    "/api/v1/investigations/*/decision-history"
                ).hasRole("SUPERVISOR")

                // Monitoring dashboard and aggregates
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/monitoring/dashboard",
                    "/api/v1/monitoring/summary",
                    "/api/v1/monitoring/risk-distribution",
                    "/api/v1/monitoring/severity-distribution",
                    "/api/v1/monitoring/trends"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Analyst-only suspicious transaction details
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/monitoring/recent-suspicious"
                ).hasRole("FRAUD_ANALYST")

                // Administrator - user administration
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/admin/users"
                ).hasRole("ADMINISTRATOR")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/admin/users"
                ).hasRole("ADMINISTRATOR")

                // Administrator - audit history
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/audit/history"
                ).hasRole("ADMINISTRATOR")

                // Administrator - dataset population
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/datasets/populate"
                ).hasRole("ADMINISTRATOR")

                // Default-deny security policy
                .anyRequest().denyAll()
            )

            // CSRF protection
            .csrf(csrf ->
                csrf.csrfTokenRepository(
                    csrfRepository
                )
            )

            // Disable default authentication mechanisms
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)

            // Server-managed sessions
            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.IF_REQUIRED
                )
            )

            // Authentication and authorization errors
            .exceptionHandling(errors -> errors

                // Unauthenticated requests
                .authenticationEntryPoint(
                    (request, response, exception) ->
                        writeError(
                            response,
                            401,
                            "UNAUTHORIZED",
                            "Authentication required"
                        )
                )

                // Authenticated but unauthorized requests
                .accessDeniedHandler(
                    (request, response, exception) -> {

                        // CSRF failures are not classified
                        // as ordinary authorization denials.
                        if (!(exception instanceof CsrfException)) {

                            Authentication authentication =
                                SecurityContextHolder
                                    .getContext()
                                    .getAuthentication();

                            boolean authenticated =
                                authentication != null
                                && authentication.isAuthenticated()
                                && !(authentication instanceof
                                    AnonymousAuthenticationToken);

                            if (authenticated) {

                                String path =
                                    request.getRequestURI();

                                // Record only a fixed resource category.
                                // Never store request parameters,
                                // credentials, or session identifiers.
                                String protectedArea;

                                if (path.startsWith(
                                        "/api/v1/admin/")) {

                                    protectedArea =
                                        "USER_ADMINISTRATION";

                                } else if (path.startsWith(
                                        "/api/v1/transactions")) {

                                    protectedArea =
                                        "TRANSACTIONS";

                                } else if (path.startsWith(
                                        "/api/v1/alerts")) {

                                    protectedArea =
                                        "ALERTS";

                                } else if (path.startsWith(
                                        "/api/v1/investigations")) {

                                    protectedArea =
                                        "INVESTIGATIONS";

                                } else if (path.startsWith(
                                        "/api/v1/monitoring")) {

                                    protectedArea =
                                        "MONITORING";

                                } else {

                                    protectedArea =
                                        "OTHER_PROTECTED";
                                }

                                try {

                                    // TASK-053:
                                    // Persist the authorization denial
                                    // independently of business rollback.
                                    auditLoggingService
                                        .recordAuthorizationDenied(
                                            authentication.getName(),
                                            protectedArea
                                        );

                                } catch (RuntimeException auditFailure) {

                                    // The operation remains denied.
                                    // Internal audit failures are
                                    // never exposed in the HTTP response.
                                    LOGGER.error(
                                        "Authorization-denial audit persistence failed (type={})",
                                        auditFailure
                                            .getClass()
                                            .getSimpleName()
                                    );
                                }
                            }
                        }

                        // Always preserve the existing
                        // forbidden response contract.
                        writeError(
                            response,
                            403,
                            "FORBIDDEN",
                            "Access denied"
                        );
                    }
                )
            );

        return http.build();
    }

    private static void writeError(
            HttpServletResponse response,
            int status,
            String code,
            String message) throws IOException {

        String requestId =
            UUID.randomUUID().toString();

        response.setStatus(status);

        response.setContentType(
            MediaType.APPLICATION_JSON_VALUE
        );

        response.setCharacterEncoding("UTF-8");

        response.setHeader(
            "X-Request-Id",
            requestId
        );

        response.getWriter().write("""
            {"code":"%s","message":"%s","fieldErrors":{},"requestId":"%s","timestamp":"%s"}
            """.formatted(
                code,
                message,
                requestId,
                Instant.now()
            ));
    }
}
