
package com.finguard.enterprise.auditlogging;

import com.finguard.backend.BackendApplication;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
class AuditHistoryIntegrationTest {

    @Autowired
    WebApplicationContext webContext;

    @Autowired
    FilterChainProxy securityFilterChain;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    AuditHistoryController controller;

    private MockMvc mvc;

    private final List<UUID> actors = new ArrayList<>();

    private record Actor(
        UUID id,
        MockHttpSession session
    ) {}

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
            .webAppContextSetup(webContext)
            .addFilters(securityFilterChain)
            .build();
    }

    private MockHttpSession sessionFor(
            UUID id,
            String sessionRole) {

        var authentication =
            new UsernamePasswordAuthenticationToken(
                id.toString(),
                null,
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_" + sessionRole
                    )
                )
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

        return session;
    }

    private Actor actor(String role) {

        UUID id = UUID.randomUUID();
        actors.add(id);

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
            .param("login", "task054-" + id)
            .param("role", role)
            .update();

        return new Actor(
            id,
            sessionFor(id, role)
        );
    }

    private void audit(
            UUID actorId,
            String eventType,
            String outcomeCode) {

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
                :eventType,
                CURRENT_TIMESTAMP,
                'USER_ACCOUNT',
                :resourceId,
                :outcomeCode
            )
            """)
            .param("actorId", actorId)
            .param("eventType", eventType)
            .param("resourceId", actorId.toString())
            .param("outcomeCode", outcomeCode)
            .update();
    }

    private long auditCount(UUID actorId) {
        return jdbcClient.sql("""
            SELECT COUNT(*)
            FROM finguard.audit_event
            WHERE actor_user_id = :actorId
            """)
            .param("actorId", actorId)
            .query(Long.class)
            .single();
    }

    @Test
    void administratorCanReadAuditWithoutChangingRecords()
            throws Exception {

        Actor admin = actor("ADMINISTRATOR");

        audit(admin.id(), "TASK054_SAMPLE", "SUCCESS");

        long before = auditCount(admin.id());

        var result = mvc.perform(
                get("/api/v1/audit/history")
                    .param("eventType", "TASK054_SAMPLE")
                    .session(admin.session())
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].eventType")
                .value("TASK054_SAMPLE"))
            .andExpect(jsonPath("$[0].outcomeCode")
                .value("SUCCESS"))
            .andExpect(jsonPath("$[0].actorUserId")
                .value(admin.id().toString()))
            .andReturn();

        String response =
            result.getResponse().getContentAsString();

        assertFalse(response.contains("password_verifier"));
        assertFalse(response.contains("passwordVerifier"));

        assertEquals(before, auditCount(admin.id()));
    }

    @Test
    void outcomeFilterReturnsOnlyMatchingEvents()
            throws Exception {

        Actor admin = actor("ADMINISTRATOR");

        audit(admin.id(), "TASK054_SAMPLE", "SUCCESS");
        audit(admin.id(), "TASK054_SAMPLE", "DENIED");

        mvc.perform(
                get("/api/v1/audit/history")
                    .param("eventType", "TASK054_SAMPLE")
                    .param("outcomeCode", "DENIED")
                    .session(admin.session())
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].outcomeCode")
                .value("DENIED"));
    }

    @Test
    void emptyHistoryReturnsEmptyList()
            throws Exception {

        Actor admin = actor("ADMINISTRATOR");

        mvc.perform(
                get("/api/v1/audit/history")
                    .param("eventType", "TASK054_NO_MATCH")
                    .session(admin.session())
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void analystAndSupervisorCannotReadAudit()
            throws Exception {

        Actor analyst = actor("FRAUD_ANALYST");
        Actor supervisor = actor("SUPERVISOR");

        mvc.perform(
                get("/api/v1/audit/history")
                    .session(analyst.session())
            )
            .andExpect(status().isForbidden());

        mvc.perform(
                get("/api/v1/audit/history")
                    .session(supervisor.session())
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void forgedAdministratorAuthorityIsRejected()
            throws Exception {

        Actor analyst = actor("FRAUD_ANALYST");

        var forgedSession = sessionFor(
            analyst.id(),
            "ADMINISTRATOR"
        );

        mvc.perform(
                get("/api/v1/audit/history")
                    .session(forgedSession)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void unauthenticatedUserCannotReadAudit()
            throws Exception {

        mvc.perform(get("/api/v1/audit/history"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidFilterReturnsBadRequest()
            throws Exception {

        Actor admin = actor("ADMINISTRATOR");

        mvc.perform(
                get("/api/v1/audit/history")
                    .param("eventType", "INVALID FILTER !")
                    .session(admin.session())
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("INVALID_AUDIT_FILTER"));
    }

    @Test
    void databaseErrorResponseDoesNotLeakSecrets() {

        var failure =
            new DataAccessResourceFailureException(
                "SECRET_DATABASE_PASSWORD"
            );

        var response =
            controller.databaseUnavailable(failure);

        assertEquals(
            503,
            response.getStatusCode().value()
        );

        assertNotNull(response.getBody());

        assertFalse(
            response.getBody().toString()
                .contains("SECRET_DATABASE_PASSWORD")
        );
    }

    @AfterEach
    void cleanup() {

        // These tests run without test-level @Transactional
        // so denial audit events committed through
        // REQUIRES_NEW can be cleaned up as well.
        for (UUID actorId : actors) {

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

        actors.clear();
    }
}
