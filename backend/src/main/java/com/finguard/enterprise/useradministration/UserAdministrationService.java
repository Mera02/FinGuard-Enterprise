
package com.finguard.enterprise.useradministration;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;

@Service
public class UserAdministrationService {

    private final JdbcClient jdbcClient;
    private final PasswordEncoder passwordEncoder;
    private final UserAdministrationAccessGuard accessGuard;

    public UserAdministrationService(
            JdbcClient jdbcClient,
            PasswordEncoder passwordEncoder,
            UserAdministrationAccessGuard accessGuard) {

        this.jdbcClient = jdbcClient;
        this.passwordEncoder = passwordEncoder;
        this.accessGuard = accessGuard;
    }

    public record UserView(
            UUID id,
            String loginIdentifier,
            String roleCode,
            String eligibilityCode) {
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class AccountConflictException
            extends RuntimeException {

        public AccountConflictException() {
            super("Login identifier already exists");
        }
    }

    @Transactional(readOnly = true)
    public List<UserView> listUsers(
            Authentication authentication) {

        accessGuard.requireAdministrator(authentication);

        return jdbcClient.sql("""
            SELECT
                id,
                login_identifier,
                role_code,
                eligibility_code
            FROM finguard.user_account
            ORDER BY login_identifier, id
            LIMIT 100
            """)
            .query((rs, rowNum) ->
                new UserView(
                    rs.getObject("id", UUID.class),
                    rs.getString("login_identifier"),
                    rs.getString("role_code"),
                    rs.getString("eligibility_code")
                )
            )
            .list();
    }

    @Transactional
    public UserView createUser(
            String loginIdentifier,
            String rawPassword,
            String roleCode,
            Authentication authentication) {

        UUID administratorId =
            accessGuard.requireAdministrator(authentication);

        String validatedLogin =
            UserAccountRules.requireLoginIdentifier(
                loginIdentifier
            );

        String validatedRole =
            UserAccountRules.requireRole(roleCode);

        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException(
                "Password is required"
            );
        }

        // Reuse the existing BCrypt PasswordEncoder.
        String verifier =
            UserAccountRules.requirePasswordVerifier(
                passwordEncoder.encode(rawPassword)
            );

        UserView created = jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                login_identifier,
                password_verifier,
                role_code,
                eligibility_code
            )
            VALUES (
                :login,
                :verifier,
                :role,
                'ACTIVE'
            )
            ON CONFLICT (login_identifier) DO NOTHING
            RETURNING
                id,
                login_identifier,
                role_code,
                eligibility_code
            """)
            .param("login", validatedLogin)
            .param("verifier", verifier)
            .param("role", validatedRole)
            .query((rs, rowNum) ->
                new UserView(
                    rs.getObject("id", UUID.class),
                    rs.getString("login_identifier"),
                    rs.getString("role_code"),
                    rs.getString("eligibility_code")
                )
            )
            .optional()
            .orElseThrow(AccountConflictException::new);

        // Account creation and audit share one transaction.
        jdbcClient.sql("""
            INSERT INTO finguard.audit_event (
                actor_user_id,
                event_type,
                occurred_at,
                resource_type,
                resource_identifier,
                outcome_code
            )
            VALUES (
                :actorId,
                'USER_ACCOUNT_CREATED',
                CURRENT_TIMESTAMP,
                'USER_ACCOUNT',
                :resourceId,
                'SUCCESS'
            )
            """)
            .param("actorId", administratorId)
            .param("resourceId", created.id().toString())
            .update();

        return created;
    }
}
