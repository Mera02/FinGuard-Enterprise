
package com.finguard.enterprise.useradministration;

import com.finguard.backend.BackendApplication;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class UserAdministrationFoundationTest {

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    UserAdministrationAccessGuard guard;

    private record TestActor(
        UUID id,
        String login,
        Authentication authentication
    ) {}

    private TestActor actor(String role) {

        UUID id = UUID.randomUUID();
        String login = "task051-" + id;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code
            )
            VALUES (
                :id,
                :login,
                'test-verifier',
                :role
            )
            """)
            .param("id", id)
            .param("login", login)
            .param("role", role)
            .update();

        Authentication auth =
            new UsernamePasswordAuthenticationToken(
                id.toString(),
                "unused",
                List.of(new SimpleGrantedAuthority(
                    "ROLE_" + role
                ))
            );

        return new TestActor(id, login, auth);
    }

    @Test
    void approvedRolesPassValidation() {
        for (String role : List.of(
                "ADMINISTRATOR",
                "FRAUD_ANALYST",
                "SUPERVISOR")) {

            assertEquals(
                role,
                UserAccountRules.requireRole(role)
            );
        }
    }

    @Test
    void invalidRolesAreRejected() {
        for (String role : List.of(
                "SUPER_ADMIN",
                "USER",
                "ANALYST",
                "")) {

            assertThrows(
                IllegalArgumentException.class,
                () -> UserAccountRules.requireRole(role)
            );
        }

        assertThrows(
            IllegalArgumentException.class,
            () -> UserAccountRules.requireRole(null)
        );
    }

    @Test
    void blankLoginAndVerifierAreRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> UserAccountRules
                .requireLoginIdentifier(" ")
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> UserAccountRules
                .requirePasswordVerifier(null)
        );
    }

    @Test
    void administratorUuidPrincipalIsAccepted() {
        TestActor admin = actor("ADMINISTRATOR");

        assertEquals(
            admin.id(),
            guard.requireAdministrator(
                admin.authentication()
            )
        );
    }

    @Test
    void administratorLoginPrincipalIsAccepted() {
        TestActor admin = actor("ADMINISTRATOR");

        Authentication auth =
            new UsernamePasswordAuthenticationToken(
                admin.login(),
                "unused",
                admin.authentication().getAuthorities()
            );

        assertEquals(
            admin.id(),
            guard.requireAdministrator(auth)
        );
    }

    @Test
    void analystAndSupervisorAreRejected() {
        for (String role : List.of(
                "FRAUD_ANALYST",
                "SUPERVISOR")) {

            TestActor user = actor(role);

            assertThrows(
                AccessDeniedException.class,
                () -> guard.requireAdministrator(
                    user.authentication()
                )
            );
        }
    }

    @Test
    void forgedAdministratorAuthorityIsRejected() {
        TestActor analyst = actor("FRAUD_ANALYST");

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
            () -> guard.requireAdministrator(forged)
        );
    }

    @Test
    void missingAuthenticationIsRejected() {
        assertThrows(
            AccessDeniedException.class,
            () -> guard.requireAdministrator(null)
        );
    }
}
