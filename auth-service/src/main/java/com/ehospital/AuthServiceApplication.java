package com.ehospital;

import com.ehospital.bootstrap.LocalDotEnv;
import com.ehospital.config.DatabaseInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * AuthServiceApplication - Entry point for the Authentication & Authorization microservice.
 *
 * Purpose:
 *   Handles user authentication (login/register), JWT token management,
 *   role-based access control (RBAC), and password management for the
 *   E-Hospital SaaS platform.
 *
 * Startup flow:
 *   1. DatabaseInitializer.createDatabaseIfNotExists() - creates 'ehospital' DB if missing
 *   2. SpringApplication.run() - starts Spring Boot context, Flyway migrations, Tomcat
 *
 * Port: 8081
 */
@SpringBootApplication
public class AuthServiceApplication {
    public static void main(String[] args) {
        // So auth-service/.env works with plain `mvn spring-boot:run` (no shell export).
        LocalDotEnv.loadIfPresent();
        DatabaseInitializer.createDatabaseIfNotExists(
                getEnv("DB_HOST", "localhost"),
                Integer.parseInt(getEnv("DB_PORT", "5432")),
                getEnv("DB_NAME", "ehospital"),
                getEnv("DB_USERNAME", "postgres"),
                getEnv("DB_PASSWORD", "postgres")
        );
        SpringApplication.run(AuthServiceApplication.class, args);
    }

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.isEmpty()) ? value : defaultValue;
    }
}
