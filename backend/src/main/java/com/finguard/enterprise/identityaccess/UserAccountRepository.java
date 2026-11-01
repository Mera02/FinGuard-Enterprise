
package com.finguard.enterprise.identityaccess;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserAccountRepository {

    private final JdbcClient jdbcClient;

    public UserAccountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<StoredAccount> findByLoginIdentifier(
            String loginIdentifier) {

        return jdbcClient.sql("""
            SELECT id,
                   password_verifier,
                   role_code,
                   eligibility_code
            FROM finguard.user_account
            WHERE login_identifier = :loginIdentifier
            """)
            .param("loginIdentifier", loginIdentifier)
            .query((rs, rowNum) -> new StoredAccount(
                rs.getObject("id", UUID.class),
                rs.getString("password_verifier"),
                rs.getString("role_code"),
                rs.getString("eligibility_code")
            ))
            .optional();
    }

    public record StoredAccount(
        UUID id,
        String passwordVerifier,
        String roleCode,
        String eligibilityCode
    ) {}
}
