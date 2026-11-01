
package com.finguard.enterprise.identityaccess;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@Profile("dev")
public class DevAccountSeeder implements ApplicationRunner {

    private final JdbcClient jdbcClient;
    private final PasswordEncoder passwordEncoder;

    public DevAccountSeeder(
            JdbcClient jdbcClient,
            PasswordEncoder passwordEncoder) {

        this.jdbcClient = jdbcClient;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {

        String password =
            System.getenv("FINGUARD_DEV_SEED_PASSWORD");

        if (password == null || password.isBlank()) {
            return;
        }

        String[][] accounts = {
            {"dev.admin", "ADMINISTRATOR"},
            {"dev.analyst", "FRAUD_ANALYST"},
            {"dev.supervisor", "SUPERVISOR"}
        };

        for (String[] account : accounts) {

            int inserted = jdbcClient.sql("""
                INSERT INTO finguard.user_account (
                    login_identifier,
                    password_verifier,
                    role_code,
                    eligibility_code
                )
                VALUES (
                    :loginIdentifier,
                    :passwordVerifier,
                    :roleCode,
                    'ACTIVE'
                )
                ON CONFLICT (login_identifier) DO NOTHING
                """)
                .param("loginIdentifier", account[0])
                .param("passwordVerifier",
                    passwordEncoder.encode(password))
                .param("roleCode", account[1])
                .update();

            System.out.println(
                "DEV SEED: " + account[0] +
                (inserted == 1 ? " created" : " already exists")
            );
        }
    }
}
