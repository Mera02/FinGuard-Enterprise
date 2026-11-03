
package com.finguard.enterprise.investigationmanagement;

import com.finguard.backend.BackendApplication;
import com.finguard.enterprise.alertmanagement.AlertUniquenessService;
import com.finguard.enterprise.fraudevaluation.FraudEvaluationPersistenceService;
import com.finguard.enterprise.fraudevaluation.FraudRuleOutcome;
import com.finguard.enterprise.fraudevaluation.FraudRuleSetService.RuleSetResult;
import com.finguard.enterprise.riskscoring.RiskScoringService;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = BackendApplication.class)
@ActiveProfiles("test")
@Transactional
class InvestigationReadIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private RiskScoringService scoringService;

    @Autowired
    private FraudEvaluationPersistenceService persistenceService;

    @Autowired
    private AlertUniquenessService alertService;

    @Autowired
    private InvestigationCreationService creationService;

    @Autowired
    private InvestigationReadService readService;

    private Authentication actor(String role) {

        UUID userId = UUID.randomUUID();
        String login = "task042-" + userId;

        jdbcClient.sql("""
            INSERT INTO finguard.user_account (
                id,
                login_identifier,
                password_verifier,
                role_code
            )
            VALUES (
                :id, :login, 'test-verifier', :role
            )
            """)
            .param("id", userId)
            .param("login", login)
            .param("role", role)
            .update();

        return new UsernamePasswordAuthenticationToken(
            login,
            "unused",
            List.of(
                new SimpleGrantedAuthority(
                    "ROLE_" + role
                )
            )
        );
    }

    private UUID createInvestigation(
            Authentication analyst) {

        UUID transactionId = UUID.randomUUID();

        jdbcClient.sql("""
            INSERT INTO finguard.synthetic_transaction (
                id,
                source_account_identifier,
                destination_account_identifier,
                amount,
                currency_code,
                transaction_timestamp
            )
            VALUES (
                :id,
                :source,
                'TASK042-DEST',
                15000.0000,
                'BAM',
                :timestamp
            )
            """)
            .param("id", transactionId)
            .param("source", "TASK042-" + transactionId)
            .param(
                "timestamp",
                OffsetDateTime.now(ZoneOffset.UTC)
            )
            .update();

        var assessment = scoringService.assess(
            new RuleSetResult(
                transactionId,
                List.of(
                    new FraudRuleOutcome(
                        "HIGH_AMOUNT_BAM",
                        true,
                        new BigDecimal("50.0000"),
                        "High amount triggered."
                    ),
                    new FraudRuleOutcome(
                        "SOURCE_VELOCITY_60M",
                        false,
                        new BigDecimal("0.0000"),
                        "Velocity did not trigger."
                    ),
                    new FraudRuleOutcome(
                        "OFF_HOURS_UTC",
                        false,
                        new BigDecimal("0.0000"),
                        "Off hours did not trigger."
                    )
                )
            )
        );

        UUID evaluationId =
            persistenceService.saveCompleted(assessment);

        UUID alertId = alertService
            .createIfQualified(evaluationId)
            .orElseThrow()
            .alertId();

        jdbcClient.sql("""
            UPDATE finguard.fraud_alert
            SET status_code = 'IN_REVIEW'
            WHERE id = :alertId
            """)
            .param("alertId", alertId)
            .update();

        return creationService
            .create(alertId, analyst)
            .investigationId();
    }


    
    @Test
    void uuidPrincipalCanReadInvestigations() {

        Authentication analyst = actor("FRAUD_ANALYST");

        UUID userId = jdbcClient.sql("""
            SELECT id
            FROM finguard.user_account
            WHERE login_identifier = :login
            """)
            .param("login", analyst.getName())
            .query(UUID.class)
            .single();

        Authentication uuidPrincipal =
            new UsernamePasswordAuthenticationToken(
                userId.toString(),
                "unused",
                analyst.getAuthorities()
            );

        assertDoesNotThrow(() ->
            readService.findRecent(uuidPrincipal)
        );
    }



    @Test
    void analystCanListStoredInvestigations() {

        Authentication analyst = actor("FRAUD_ANALYST");
        UUID id = createInvestigation(analyst);

        var investigation = readService.findRecent(analyst)
            .stream()
            .filter(item ->
                item.investigationId().equals(id)
            )
            .findFirst()
            .orElseThrow();

        assertEquals("OPEN", investigation.statusCode());
        assertEquals(
            "IN_REVIEW",
            investigation.alertStatusCode()
        );
        assertEquals(
            "ELEVATED",
            investigation.alertSeverityCode()
        );
        assertEquals(
            new BigDecimal("50.0000"),
            investigation.riskScore()
        );
    }

    @Test
    void supervisorCanListInvestigations() {

        Authentication analyst = actor("FRAUD_ANALYST");
        Authentication supervisor = actor("SUPERVISOR");

        UUID id = createInvestigation(analyst);

        assertTrue(
            readService.findRecent(supervisor)
                .stream()
                .anyMatch(item ->
                    item.investigationId().equals(id)
                )
        );
    }

    @Test
    void detailsIncludeAlertTransactionAndRiskRules() {

        Authentication analyst = actor("FRAUD_ANALYST");
        UUID id = createInvestigation(analyst);

        var details = readService
            .findById(id, analyst)
            .orElseThrow();

        assertEquals(id, details.investigationId());
        assertEquals("OPEN", details.statusCode());

        assertEquals(
            details.originatingAlertId(),
            details.alert().alertId()
        );

        assertEquals(
            "BAM",
            details.alert().currencyCode()
        );

        assertEquals(
            new BigDecimal("15000.0000"),
            details.alert().amount()
        );

        assertEquals(
            3,
            details.alert().evaluation()
                .ruleOutcomes().size()
        );
    }

    @Test
    void supervisorCanViewInvestigationDetails() {

        Authentication analyst = actor("FRAUD_ANALYST");
        Authentication supervisor = actor("SUPERVISOR");

        UUID id = createInvestigation(analyst);

        assertTrue(
            readService.findById(id, supervisor)
                .isPresent()
        );
    }

    @Test
    void nonexistentInvestigationReturnsEmpty() {

        Authentication analyst = actor("FRAUD_ANALYST");

        assertTrue(
            readService.findById(
                UUID.randomUUID(),
                analyst
            ).isEmpty()
        );
    }

    @Test
    void administratorCannotListInvestigations() {

        Authentication admin = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> readService.findRecent(admin)
        );
    }

    @Test
    void administratorCannotReadInvestigationDetails() {

        Authentication admin = actor("ADMINISTRATOR");

        assertThrows(
            AccessDeniedException.class,
            () -> readService.findById(
                UUID.randomUUID(),
                admin
            )
        );
    }

    @Test
    void forgedSessionRoleIsRejected() {

        Authentication admin = actor("ADMINISTRATOR");

        Authentication forged =
            new UsernamePasswordAuthenticationToken(
                admin.getName(),
                "unused",
                List.of(
                    new SimpleGrantedAuthority(
                        "ROLE_FRAUD_ANALYST"
                    )
                )
            );

        assertThrows(
            AccessDeniedException.class,
            () -> readService.findRecent(forged)
        );
    }
}
