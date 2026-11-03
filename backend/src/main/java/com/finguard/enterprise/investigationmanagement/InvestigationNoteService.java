
package com.finguard.enterprise.investigationmanagement;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.finguard.enterprise.auditlogging.AuditLoggingService;


@Service
public class InvestigationNoteService {

    private final JdbcClient jdbcClient;

    
    private final AuditLoggingService auditLoggingService;

    public InvestigationNoteService(
            JdbcClient jdbcClient,
            AuditLoggingService auditLoggingService) {

        this.jdbcClient = jdbcClient;
        this.auditLoggingService = auditLoggingService;
    }


    public record NoteView(
        UUID noteId,
        UUID investigationId,
        UUID authorUserId,
        String content,
        Instant createdAt
    ) {}

    private record Actor(UUID id, String roleCode) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static class InvestigationNotFoundException
            extends RuntimeException {

        public InvestigationNotFoundException() {
            super("Investigation not found");
        }
    }

    @ResponseStatus(HttpStatus.CONFLICT)
    public static class NoteConflictException
            extends RuntimeException {

        public NoteConflictException(String message) {
            super(message);
        }
    }

    private Actor requireActor(
            Authentication authentication,
            boolean writing) {

        if (authentication == null ||
                !authentication.isAuthenticated()) {
            throw new AccessDeniedException(
                "Authentication required"
            );
        }

        Actor actor = jdbcClient.sql("""
            SELECT id, role_code
            FROM finguard.user_account
            WHERE login_identifier = :login
            OR id::text = :login
            """)
            .param("login", authentication.getName())
            .query((rs, rowNum) ->
                new Actor(
                    rs.getObject("id", UUID.class),
                    rs.getString("role_code")
                )
            )
            .optional()
            .orElseThrow(() ->
                new AccessDeniedException(
                    "Authenticated account not found"
                )
            );

        boolean permitted = writing
            ? "FRAUD_ANALYST".equals(actor.roleCode())
            : "FRAUD_ANALYST".equals(actor.roleCode())
                || "SUPERVISOR".equals(actor.roleCode());

        boolean sessionRoleMatches =
            authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                    ("ROLE_" + actor.roleCode())
                        .equals(authority.getAuthority())
                );

        if (!permitted || !sessionRoleMatches) {
            throw new AccessDeniedException(
                "Investigation note access denied"
            );
        }

        return actor;
    }

    private static NoteView mapNote(ResultSet rs)
            throws SQLException {

        return new NoteView(
            rs.getObject("id", UUID.class),
            rs.getObject("investigation_id", UUID.class),
            rs.getObject("author_user_id", UUID.class),
            rs.getString("content"),
            rs.getObject(
                "created_at",
                OffsetDateTime.class
            ).toInstant()
        );
    }

    @Transactional
    public NoteView addNote(
            UUID investigationId,
            String content,
            Authentication authentication) {

        if (investigationId == null) {
            throw new IllegalArgumentException(
                "Investigation ID is required"
            );
        }

        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException(
                "Investigation note must not be blank"
            );
        }

        Actor actor = requireActor(authentication, true);

        // Lock the investigation so note creation and
        // status changes cannot interleave incorrectly.
        String status = jdbcClient.sql("""
            SELECT status_code
            FROM finguard.investigation
            WHERE id = :investigationId
            FOR UPDATE
            """)
            .param("investigationId", investigationId)
            .query(String.class)
            .optional()
            .orElseThrow(
                InvestigationNotFoundException::new
            );

        if (!"OPEN".equals(status) &&
                !"IN_PROGRESS".equals(status)) {

            throw new NoteConflictException(
                "Notes cannot be added to this investigation"
            );
        }

        
        NoteView created = jdbcClient.sql("""
            INSERT INTO finguard.investigation_note (
                investigation_id,
                author_user_id,
                content
            )
            VALUES (
                :investigationId,
                :authorId,
                :content
            )
            RETURNING
                id,
                investigation_id,
                author_user_id,
                content,
                created_at
            """)
            .param("investigationId", investigationId)
            .param("authorId", actor.id())
            .param("content", content)
            .query((rs, rowNum) -> mapNote(rs))
            .single();

        auditLoggingService.recordInvestigationNoteAdded(
            actor.id(),
            investigationId
        );

        return created;

    }

    @Transactional(readOnly = true)
    public List<NoteView> findNotes(
            UUID investigationId,
            Authentication authentication) {

        if (investigationId == null) {
            throw new IllegalArgumentException(
                "Investigation ID is required"
            );
        }

        requireActor(authentication, false);

        boolean exists = jdbcClient.sql("""
            SELECT EXISTS (
                SELECT 1
                FROM finguard.investigation
                WHERE id = :investigationId
            )
            """)
            .param("investigationId", investigationId)
            .query(Boolean.class)
            .single();

        if (!exists) {
            throw new InvestigationNotFoundException();
        }

        return jdbcClient.sql("""
            SELECT
                id,
                investigation_id,
                author_user_id,
                content,
                created_at
            FROM finguard.investigation_note
            WHERE investigation_id = :investigationId
            ORDER BY created_at ASC, id ASC
            """)
            .param("investigationId", investigationId)
            .query((rs, rowNum) -> mapNote(rs))
            .list();
    }
}
