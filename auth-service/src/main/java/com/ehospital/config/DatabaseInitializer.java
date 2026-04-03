package com.ehospital.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import org.slf4j.Logger;

import org.slf4j.LoggerFactory;

/**
 * DatabaseInitializer - Auto-creates the PostgreSQL database on application startup.
 *
 * Purpose:
 *   This utility runs BEFORE Spring context starts (called from main() method).
 *   It connects to PostgreSQL's default 'postgres' database, checks if the
 *   'ehospital' database exists, and creates it if not.
 *
 * Why it's needed:
 *   Without this, the application would fail on first run with
 *   "FATAL: database 'ehospital' does not exist" because Spring's DataSource
 *   tries to connect to a database that hasn't been created yet.
 *
 * Flow:
 *   1. Connects to jdbc:postgresql://host:port/postgres (default DB)
 *   2. Queries pg_database to check if 'ehospital' exists
 *   3. If not found, executes CREATE DATABASE ehospital
 *   4. Returns control to main() which then starts Spring Boot
 */
public class DatabaseInitializer {
    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);
    private DatabaseInitializer() {}

    public static void createDatabaseIfNotExists(String host, int port, String dbName, String username, String password) {
        String postgresUrl = String.format("jdbc:postgresql://%s:%d/postgres", host, port);

        try (Connection conn = DriverManager.getConnection(postgresUrl, username, password);
             Statement stmt = conn.createStatement()) {

            ResultSet rs = stmt.executeQuery(
                    String.format("SELECT 1 FROM pg_database WHERE datname = '%s'", dbName)
            );

            if (!rs.next()) {
                stmt.execute("CREATE DATABASE " + dbName);
                System.out.println("Database '" + dbName + "' created successfully.");
                log.info("Database '{}' created successfully.", dbName);

            }

        } catch (Exception e) {
            System.err.println("Could not auto-create database: " + e.getMessage());
            log.warn("Could not auto-create database: {}", e.getMessage());

        }
    }
}
