
package com.finguard.enterprise.identityaccess;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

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
            CsrfTokenRepository csrfRepository) throws Exception {

        http
            .securityContext(context ->
                context.securityContextRepository(contextRepository)
            )


            .authorizeHttpRequests(auth -> auth

                // Error dispatch
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()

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

                // Fraud alert reading
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/alerts",
                    "/api/v1/alerts/{id}"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Alert status changes
                // Exact transition permissions are checked
                // again in the business service.
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/alerts/{id}/status"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Investigation creation
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/alerts/{id}/investigations"
                ).hasRole("FRAUD_ANALYST")

                // Supervisor-only decision history
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations/{id}/history"
                ).hasRole("SUPERVISOR")

                // Investigation reading
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations",
                    "/api/v1/investigations/{id}"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Investigation notes
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/investigations/{id}/notes"
                ).hasRole("FRAUD_ANALYST")

                // Investigation status changes
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/investigations/{id}/status"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                // Monitoring
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/monitoring/dashboard"
                ).hasAnyRole(
                    "FRAUD_ANALYST",
                    "SUPERVISOR"
                )

                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/transactions/search"
                ).hasRole("FRAUD_ANALYST")

                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/evaluations",
                    "/api/v1/evaluations/*"
                ).hasRole("FRAUD_ANALYST")

                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/alerts",
                    "/api/v1/alerts/*"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")


                
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/investigations"
                ).hasRole("FRAUD_ANALYST")


                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations",
                    "/api/v1/investigations/*"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")

                
                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations/*/notes"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/investigations/*/notes"
                ).hasRole("FRAUD_ANALYST")


            
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/investigations/*/decision-history"
                ).hasRole("SUPERVISOR")


                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/monitoring/recent-suspicious"
                ).hasRole("FRAUD_ANALYST")

                
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/admin/users"
                ).hasRole("ADMINISTRATOR")

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/admin/users"
                ).hasRole("ADMINISTRATOR")



                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/monitoring/summary",
                    "/api/v1/monitoring/risk-distribution",
                    "/api/v1/monitoring/severity-distribution",
                    "/api/v1/monitoring/trends"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")



            
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/investigations/*/status"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")



                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/alerts/search"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")

                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/v1/alerts/*/status"
                ).hasAnyRole("FRAUD_ANALYST", "SUPERVISOR")



                // Audit history
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/audit/history"
                ).hasRole("ADMINISTRATOR")


                // Administrator-only dataset population
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/datasets/populate"
                ).hasRole("ADMINISTRATOR")

                // Default-deny security policy
                .anyRequest().denyAll()
            )

            .csrf(csrf ->
                csrf.csrfTokenRepository(csrfRepository)
            )

            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.IF_REQUIRED
                )
            )

            .exceptionHandling(errors -> errors

                .authenticationEntryPoint(
                    (request, response, exception) ->
                        writeError(
                            response,
                            401,
                            "UNAUTHORIZED",
                            "Authentication required"
                        )
                )

                .accessDeniedHandler(
                    (request, response, exception) ->
                        writeError(
                            response,
                            403,
                            "FORBIDDEN",
                            "Access denied"
                        )
                )
            );

        return http.build();
    }

    private static void writeError(
            HttpServletResponse response,
            int status,
            String code,
            String message) throws IOException {

        String requestId = UUID.randomUUID().toString();

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader("X-Request-Id", requestId);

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
