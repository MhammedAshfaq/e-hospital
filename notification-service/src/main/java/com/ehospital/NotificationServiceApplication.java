package com.ehospital;

import com.ehospital.config.DatabaseInitializer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * NotificationServiceApplication - Entry point for the Notification microservice.
 *
 * Purpose:
 *   Centralized notification hub that handles Email, SMS, Push, WhatsApp,
 *   and In-App notifications for the E-Hospital SaaS platform.
 *   Listens to events from other services via RabbitMQ message broker.
 *
 * Startup flow:
 *   1. DatabaseInitializer.createDatabaseIfNotExists() - creates 'ehospital' DB if missing
 *   2. SpringApplication.run() - starts Spring Boot context, Flyway migrations, Tomcat
 *
 * Port: 8083
 */
@SpringBootApplication
public class NotificationServiceApplication {
    public static void main(String[] args) {
        DatabaseInitializer.createDatabaseIfNotExists(
                getEnv("DB_HOST", "localhost"),
                Integer.parseInt(getEnv("DB_PORT", "5432")),
                getEnv("DB_NAME", "ehospital"),
                getEnv("DB_USERNAME", "postgres"),
                getEnv("DB_PASSWORD", "postgres")
        );
        SpringApplication.run(NotificationServiceApplication.class, args);
    }

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value != null && !value.isEmpty()) ? value : defaultValue;
    }
}
