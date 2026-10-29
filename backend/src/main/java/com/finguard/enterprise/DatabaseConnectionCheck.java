
package com.finguard.enterprise;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration
public class DatabaseConnectionCheck {

    @Bean
    ApplicationRunner verifyDatabaseConnection(JdbcClient jdbcClient) {
        return args -> {
            Integer tables = jdbcClient.sql("""
                SELECT COUNT(*)
                FROM information_schema.tables
                WHERE table_schema = 'finguard'
                  AND table_type = 'BASE TABLE'
                """)
                .query(Integer.class)
                .single();

            System.out.println(
                "FinGuard PostgreSQL connected | Tables: " + tables
            );
        };
    }
}
