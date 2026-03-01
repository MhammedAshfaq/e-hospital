package com.ehospital;

import com.ehospital.config.DatabaseInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * UserServiceApplication - Entry point for the User Profiles & Staff Management microservice.
 *
 * Purpose:
 *   Manages user profiles, staff assignments to branches/departments,
 *   duty schedules, and employee directory for the E-Hospital SaaS platform.
 *
 * Startup flow:
 *   1. DatabaseInitializer.createDatabaseIfNotExists() - creates 'ehospital' DB if missing
 *   2. SpringApplication.run() - starts Spring Boot context, Flyway migrations, Tomcat
 *
 * Port: 8082
 */
@SpringBootApplication
public class UserServiceApplication {
    public static void main(String[] args) {
        DatabaseInitializer.createDatabaseIfNotExists(
                getEnv("DB_HOST", "localhost"),
                Integer.parseInt(getEnv("DB_PORT", "5432")),
                getEnv("DB_NAME", "ehospital"),
                getEnv("DB_USERNAME", "postgres"),
                getEnv("DB_PASSWORD", "postgres")
        );
        SpringApplication.run(UserServiceApplication.class, args);
    }

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.isEmpty()) ? value : defaultValue;
    }
}
