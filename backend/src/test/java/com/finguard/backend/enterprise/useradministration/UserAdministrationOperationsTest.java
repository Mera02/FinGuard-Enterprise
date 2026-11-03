
package com.finguard.enterprise.useradministration;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.useradministration
    .UserAdministrationService.AccountConflictException;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication
    .UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority
    .SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class UserAdministrationOperationsTest {

    @Autowired JdbcClient jdbcClient;
    @Autowired UserAdministrationService service;
    @Autowired PasswordEncoder passwordEncoder;

    private record Actor(
        UUID id,
        Authentication authentication
    ) {}

    private Actor actor(String role) {
        UUID id = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code,
                eligibility_code
            )
            VALUES (
                :id,
                :login,
                'test-verifier',
                :role,
                'ACTIVE'
            )
            """)
            .param("id", id)
            .param("login", "task051-" + id)
            .param("role", role)
            .update();

        Authentication authentication =
            new UsernamePasswordAuthenticationToken(
                id.toString(),
                "unused",
                List.of(new SimpleGrantedAuthority(
                    "ROLE_" + role
                ))
            );

        return new Actor(id, authentication);
    }

    private long auditCount(UUID userId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE event_type = 'USER_ACCOUNT_CREATED'
              AND resource_type = 'USER_ACCOUNT'
              AND resource_identifier = :id
              AND outcome_code = 'SUCCESS'
            """)
            .param("id", userId.toString())
            .query(Long.class)
            .single();
    }

    @Test
    void administratorCanListUsers() {
        Actor admin = actor("ADMINISTRATOR");

        var users = service.listUsers(
            admin.authentication()
        );

        assertTrue(users.stream().anyMatch(
            user -> user.id().equals(admin.id())
        ));
    }

    @Test
    void administratorCreatesActiveAccountWithHashedPassword() {
        Actor admin = actor("ADMINISTRATOR");

        String login = "new-user-" + UUID.randomUUID();
        String password = "StrongTestPassword123!";

        var created = service.createUser(
            login,
            password,
            "FRAUD_ANALYST",
            admin.authentication()
        );

        assertEquals(login, created.loginIdentifier());
        assertEquals("FRAUD_ANALYST", created.roleCode());
        assertEquals("ACTIVE", created.eligibilityCode());

        String storedVerifier = jdbcClient.sql("""
            SELECT password_verifier
            FROM finguard.user_account
            WHERE id = :id
            """)
            .param("id", created.id())
            .query(String.class)
            .single();

        assertNotEquals(password, storedVerifier);

        assertTrue(passwordEncoder.matches(
            password,
            storedVerifier
        ));

        assertEquals(1L, auditCount(created.id()));
    }

    @Test
    void duplicateLoginIsRejectedWithoutSecondAudit() {
        Actor admin = actor("ADMINISTRATOR");
        String login = "duplicate-" + UUID.randomUUID();

        var first = service.createUser(
            login,
            "StrongTestPassword123!",
            "SUPERVISOR",
            admin.authentication()
        );

        assertThrows(
            AccountConflictException.class,
            () -> service.createUser(
                login,
                "AnotherTestPassword123!",
                "SUPERVISOR",
                admin.authentication()
            )
        );

        assertEquals(1L, auditCount(first.id()));
    }

    @Test
    void invalidRoleIsRejected() {
        Actor admin = actor("ADMINISTRATOR");

        assertThrows(
            IllegalArgumentException.class,
            () -> service.createUser(
                "invalid-" + UUID.randomUUID(),
                "StrongTestPassword123!",
                "SUPER_ADMIN",
                admin.authentication()
            )
        );
    }

    @Test
    void blankCredentialsAreRejected() {
        Actor admin = actor("ADMINISTRATOR");

        assertThrows(
            IllegalArgumentException.class,
            () -> service.createUser(
                "   ",
                "StrongTestPassword123!",
                "FRAUD_ANALYST",
                admin.authentication()
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> service.createUser(
                "valid-login-" + UUID.randomUUID(),
                " ",
                "FRAUD_ANALYST",
                admin.authentication()
            )
        );
    }

    @Test
    void analystCannotCreateOrListUsers() {
        Actor analyst = actor("FRAUD_ANALYST");

        assertThrows(
            AccessDeniedException.class,
            () -> service.listUsers(
                analyst.authentication()
            )
        );

        assertThrows(
            AccessDeniedException.class,
            () -> service.createUser(
                "unauthorized-" + UUID.randomUUID(),
                "StrongTestPassword123!",
                "SUPERVISOR",
                analyst.authentication()
            )
        );
    }

    @Test
    void forgedAdministratorAuthorityIsRejected() {
        Actor analyst = actor("FRAUD_ANALYST");

        Authentication forged =
            new UsernamePasswordAuthenticationToken(
                analyst.id().toString(),
                "unused",
                List.of(new SimpleGrantedAuthority(
                    "ROLE_ADMINISTRATOR"
                ))
            );

        assertThrows(
            AccessDeniedException.class,
            () -> service.createUser(
                "forged-" + UUID.randomUUID(),
                "StrongTestPassword123!",
                "ADMINISTRATOR",
                forged
            )
        );
    }
}
