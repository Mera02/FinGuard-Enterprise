
package com.finguard.enterprise.auditlogging;

import com.finguard.backend.BackendApplication;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
class AuditAuthorizationIntegrationTest {

    @Autowired WebApplicationContext webContext;
    @Autowired FilterChainProxy securityFilterChain;
    @Autowired JdbcClient jdbcClient;

    private MockMvc mvc;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
            .webAppContextSetup(webContext)
            .addFilters(securityFilterChain)
            .build();
    }

    @Test
    void deniedAdminAccessCreatesDeniedAuditNotSuccess()
            throws Exception {

        actorId = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code,
                eligibility_code
            )
            VALUES (
                :id, :login, 'test-verifier',
                'FRAUD_ANALYST', 'ACTIVE'
            )
            """)
            .param("id", actorId)
            .param("login", "task053-" + actorId)
            .update();

        var authentication =
            new UsernamePasswordAuthenticationToken(
                actorId.toString(),
                null,
                List.of(new SimpleGrantedAuthority(
                    "ROLE_FRAUD_ANALYST"
                ))
            );

        var context =
            SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        var session = new MockHttpSession();

        session.setAttribute(
            HttpSessionSecurityContextRepository
                .SPRING_SECURITY_CONTEXT_KEY,
            context
        );

        mvc.perform(
            get("/api/v1/admin/users").session(session)
        ).andExpect(status().isForbidden());

        long deniedCount = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE actor_user_id = :actorId
              AND event_type = 'AUTHORIZATION_DENIED'
              AND resource_type = 'API'
              AND resource_identifier = 'USER_ADMINISTRATION'
              AND outcome_code = 'DENIED'
            """)
            .param("actorId", actorId)
            .query(Long.class)
            .single();

        long falseSuccessCount = jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE actor_user_id = :actorId
              AND event_type = 'AUTHORIZATION_DENIED'
              AND outcome_code = 'SUCCESS'
            """)
            .param("actorId", actorId)
            .query(Long.class)
            .single();

        assertEquals(1L, deniedCount);
        assertEquals(0L, falseSuccessCount);
    }

    @AfterEach
    void cleanup() {
        if (actorId == null) {
            return;
        }

        jdbcClient.sql("""
            DELETE FROM finguard.audit_event
            WHERE actor_user_id = :actorId
            """)
            .param("actorId", actorId)
            .update();

        jdbcClient.sql("""
            DELETE FROM finguard.user_account
            WHERE id = :actorId
            """)
            .param("actorId", actorId)
            .update();
    }
}
