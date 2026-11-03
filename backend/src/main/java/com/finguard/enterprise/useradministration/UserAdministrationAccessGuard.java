
package com.finguard.enterprise.useradministration;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UserAdministrationAccessGuard {

    private final JdbcClient jdbcClient;

    public UserAdministrationAccessGuard(
            JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional(readOnly = true)
    public UUID requireAdministrator(
            Authentication authentication) {

        if (authentication == null ||
                !authentication.isAuthenticated() ||
                authentication.getAuthorities().stream()
                    .noneMatch(authority ->
                        "ROLE_ADMINISTRATOR"
                            .equals(authority.getAuthority()))) {

            throw new AccessDeniedException(
                "Administrator permission required"
            );
        }

        String principal = authentication.getName();

        if (principal == null || principal.isBlank()) {
            throw new AccessDeniedException(
                "Invalid authenticated principal"
            );
        }

        return jdbcClient.sql("""
            SELECT id
            FROM finguard.user_account
            WHERE (
                id::text = :principal
                OR login_identifier = :principal
            )
              AND role_code = 'ADMINISTRATOR'
            """)
            .param("principal", principal)
            .query(UUID.class)
            .optional()
            .orElseThrow(() ->
                new AccessDeniedException(
                    "Administrator account not found " +
                    "or access revoked"
                )
            );
    }
}
