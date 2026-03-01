package com.ehospital.config;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * FlywayConfig - Manually configures and runs Flyway database migrations on startup.
 *
 * Purpose:
 *   Spring Boot 4.0.3's Flyway auto-configuration does not trigger automatically,
 *   so this class explicitly creates a Flyway bean and runs all pending SQL
 *   migration files from 'src/main/resources/db/migration/'.
 *
 * How it works:
 *   1. Spring creates this bean after DataSource is ready
 *   2. Flyway.repair() fixes any checksum mismatches from modified migration files
 *   3. Flyway.migrate() runs all new/pending migrations
 *   4. Already-applied migrations are skipped (safe to restart)
 *
 * Migration file naming convention:
 *   {prefix}{timestamp}__{description}.sql
 *   Example: notification_20260222125716__notification_table.sql
 */
@Configuration
public class FlywayConfig {

    @Value("${spring.flyway.sql-migration-prefix:notification_}")
    private String migrationPrefix;

    @Bean
    public Flyway flyway(DataSource dataSource) {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .schemas("public")
                .locations("classpath:db/migration")
                .table("notification_schema_history")
                .sqlMigrationPrefix(migrationPrefix)
                .baselineOnMigrate(true)
                .load();
        flyway.repair();
        flyway.migrate();
        return flyway;
    }
}
