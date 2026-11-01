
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

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

@Configuration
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
            // Store authenticated security context in HTTP sessions
            .securityContext(context ->
                context.securityContextRepository(contextRepository)
            )

            // Endpoint authorization rules
            .authorizeHttpRequests(auth -> auth

                // Allow error dispatches
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                    .permitAll()

                // Public health endpoint
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/health"
                ).permitAll()

                // Public CSRF token endpoint
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/auth/csrf"
                ).permitAll()

                // Login is public, but still requires CSRF protection
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/login"
                ).permitAll()

                // All other endpoints require authentication
                .anyRequest().authenticated()
            )

            // CSRF protection remains enabled
            .csrf(csrf ->
                csrf.csrfTokenRepository(csrfRepository)
            )

            // Disable default HTML login and HTTP Basic auth
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)

            // Custom logout is handled by AuthController
            .logout(AbstractHttpConfigurer::disable)

            // Server-managed HTTP sessions
            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.IF_REQUIRED
                )
            )

            // JSON authentication and authorization errors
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
