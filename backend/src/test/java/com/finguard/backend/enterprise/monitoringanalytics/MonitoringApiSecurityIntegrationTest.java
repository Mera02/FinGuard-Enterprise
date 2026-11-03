
package com.finguard.enterprise.monitoringanalytics;

import com.finguard.backend.BackendApplication;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication
    .UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority
    .SimpleGrantedAuthority;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.context
    .HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request
    .MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result
    .MockMvcResultMatchers.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class MonitoringApiSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JdbcClient jdbcClient;

    private MockMvc mvc;

    private static final String[] AGGREGATE_PATHS = {
        "/api/v1/monitoring/summary",
        "/api/v1/monitoring/risk-distribution",
        "/api/v1/monitoring/severity-distribution",
        "/api/v1/monitoring/trends"
    };

    private static final String SUSPICIOUS_PATH =
        "/api/v1/monitoring/recent-suspicious";

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
            .webAppContextSetup(webContext)
            .addFilters(securityFilterChain)
            .build();
    }

    private MockHttpSession sessionFor(String role) {

        UUID id = UUID.randomUUID();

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
            .param("login", "task050-" + id)
            .param("role", role)
            .update();

        var authentication =
            new UsernamePasswordAuthenticationToken(
                id.toString(),
                null,
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_" + role
                    )
                )
            );

        SecurityContext securityContext =
            SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        MockHttpSession session = new MockHttpSession();

        session.setAttribute(
            HttpSessionSecurityContextRepository
                .SPRING_SECURITY_CONTEXT_KEY,
            securityContext
        );

        return session;
    }

    @Test
    void analystCanReadAllMonitoringEndpoints()
            throws Exception {

        var session = sessionFor("FRAUD_ANALYST");

        for (String path : AGGREGATE_PATHS) {
            mvc.perform(get(path).session(session))
                .andExpect(status().isOk());
        }

        mvc.perform(get(SUSPICIOUS_PATH).session(session))
            .andExpect(status().isOk());
    }

    @Test
    void supervisorCanReadAggregatesButNotTransactionDetails()
            throws Exception {

        var session = sessionFor("SUPERVISOR");

        for (String path : AGGREGATE_PATHS) {
            mvc.perform(get(path).session(session))
                .andExpect(status().isOk());
        }

        mvc.perform(get(SUSPICIOUS_PATH).session(session))
            .andExpect(status().isForbidden());
    }

    @Test
    void administratorCannotAccessMonitoring()
            throws Exception {

        var session = sessionFor("ADMINISTRATOR");

        for (String path : AGGREGATE_PATHS) {
            mvc.perform(get(path).session(session))
                .andExpect(status().isForbidden());
        }

        mvc.perform(get(SUSPICIOUS_PATH).session(session))
            .andExpect(status().isForbidden());
    }

    @Test
    void anonymousUserCannotReadMonitoring()
            throws Exception {

        for (String path : AGGREGATE_PATHS) {
            mvc.perform(get(path))
                .andExpect(status().isUnauthorized());
        }

        mvc.perform(get(SUSPICIOUS_PATH))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void responsesContainExpectedMonitoringFields()
            throws Exception {

        var session = sessionFor("FRAUD_ANALYST");

        mvc.perform(
                get("/api/v1/monitoring/summary")
                    .session(session)
            )
            .andExpect(status().isOk())
            .andExpect(
                jsonPath("$.totalTransactions").isNumber()
            )
            .andExpect(
                jsonPath("$.completedEvaluations").isNumber()
            )
            .andExpect(
                jsonPath("$.totalAlerts").isNumber()
            )
            .andExpect(
                jsonPath("$.activeInvestigations").isNumber()
            );

        mvc.perform(
                get("/api/v1/monitoring/trends")
                    .session(session)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray());
    }
}
