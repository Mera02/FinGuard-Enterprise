
package com.finguard.enterprise.auditlogging;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;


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


    
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordInvestigationNoteAdded(
            UUID actorUserId,
            UUID investigationId) {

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
                'INVESTIGATION_NOTE_ADDED',
                CURRENT_TIMESTAMP,
                'INVESTIGATION',
                :resourceId,
                'SUCCESS'
            )
            """)
            .param("actorId", actorUserId)
            .param("resourceId", investigationId.toString())
            .update();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAuthorizationDenied(
            String principal,
            String protectedArea) {

        if (protectedArea == null ||
                !java.util.Set.of(
                    "USER_ADMINISTRATION",
                    "TRANSACTIONS",
                    "ALERTS",
                    "INVESTIGATIONS",
                    "MONITORING",
                    "OTHER_PROTECTED"
                ).contains(protectedArea)) {

            throw new IllegalArgumentException(
                "Unsupported audit resource area"
            );
        }

        UUID actorId = principal == null
            ? null
            : jdbcClient.sql("""
                SELECT id
                FROM finguard.user_account
                WHERE id::text = :principal
                OR login_identifier = :principal
                """)
                .param("principal", principal)
                .query(UUID.class)
                .optional()
                .orElse(null);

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
                'AUTHORIZATION_DENIED',
                CURRENT_TIMESTAMP,
                'API',
                :resourceArea,
                'DENIED'
            )
            """)
            .param("actorId", actorId)
            .param("resourceArea", protectedArea)
            .update();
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
