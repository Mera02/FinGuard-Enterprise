
package com.finguard.enterprise.auditlogging;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLoggingService {

    private final JdbcClient jdbcClient;

    public AuditLoggingService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccessfulCredentialVerification(UUID userId) {
        insertEvent(
            userId,
            "AUTH_CREDENTIAL_VERIFIED",
            "SUCCESS"
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailedCredentialVerification() {
        insertEvent(
            null,
            "AUTH_CREDENTIAL_REJECTED",
            "DENIED"
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLogout(UUID userId) {
        insertEvent(
            userId,
            "AUTH_SESSION_LOGOUT",
            "SUCCESS"
        );
    }

    private void insertEvent(
            UUID userId,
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
                :userId,
                :eventType,
                CURRENT_TIMESTAMP,
                :resourceType,
                :resourceIdentifier,
                :outcomeCode
            )
            """)
            .param("userId", userId)
            .param("eventType", eventType)
            .param("resourceType", "USER_ACCOUNT")
            .param("resourceIdentifier",
                userId == null ? null : userId.toString())
            .param("outcomeCode", outcomeCode)
            .update();
    }
}
