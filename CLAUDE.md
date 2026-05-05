# CLAUDE.md — E-Hospital Project

## Project Summary

Multi-tenant Hospital Management SaaS built as Spring Boot microservices.
Java 21 · Spring Boot 4.0.3 · Spring Cloud 2025.1.1 · PostgreSQL 16 · Maven multi-module.

Full documentation is in [`documents/`](./documents/index.md).

---

## Build Commands

```bash
# Build all modules
./mvnw clean install

# Build a specific service
./mvnw clean install -pl auth-service

# Package JARs (skip tests)
./mvnw clean package -DskipTests

# Run a specific service with dev profile
./mvnw spring-boot:run -pl auth-service -Dspring-boot.run.profiles=dev

# Run tests for a specific module
./mvnw test -pl auth-service
```

---

## Development Workflow

Infrastructure (Postgres, RabbitMQ, Jaeger, etc.) runs in Docker; microservices run locally.

### 1. Start infrastructure

```bash
cd docker && docker compose up -d
```

This starts: Postgres (port 5433), RabbitMQ, Jaeger, Prometheus, Grafana, pgAdmin, Loki, Promtail.

### 2. Start microservices locally (in order)

```bash
./mvnw spring-boot:run -pl service-registry -Dspring-boot.run.profiles=dev
./mvnw spring-boot:run -pl api-gateway -Dspring-boot.run.profiles=dev
./mvnw spring-boot:run -pl auth-service -Dspring-boot.run.profiles=dev
./mvnw spring-boot:run -pl user-service -Dspring-boot.run.profiles=dev
./mvnw spring-boot:run -pl notification-service -Dspring-boot.run.profiles=dev
```

### Service Ports

| Service | Port |
|---------|------|
| service-registry | 8761 |
| api-gateway | 8080 |
| auth-service | 8081 |
| user-service | 8082 |
| notification-service | 8083 |

### Infrastructure Ports (Docker)

| Service | Host Port |
|---------|-----------|
| PostgreSQL | 5433 |
| RabbitMQ | 5672 / 15672 (mgmt) |
| Jaeger | 16686 |
| Prometheus | 9090 |
| Grafana | 3000 |
| pgAdmin | 5050 |

---

## Module Structure

```
e-hospital/
├── pom.xml                        # Parent POM — groupId: com.ehospital
├── service-registry/
├── api-gateway/
├── auth-service/
├── user-service/
├── notification-service/
├── docker/
│   ├── docker-compose.yml         # Infrastructure only (no microservices)
│   └── Dockerfile                 # Shared multi-stage build (for production)
└── documents/                     # Project documentation
```

---

## Conventions

### Java Package

All services use `com.ehospital` as the base package.

### Spring Profiles

- **default** — base config in `application.yml`
- **dev** — local dev overrides in `application-dev.yml` (DB port 5433, etc.)
- Always start services with `-Dspring-boot.run.profiles=dev` for local development

### Database Migrations (Flyway)

Naming pattern — **do not deviate**:
```
{service}_{yyyyMMddHHmmss}__{description}.sql
```
Examples:
- `auth_20260222113224__table_set_up.sql`
- `notification_20260222125716__notification_table.sql`

Each service has its own Flyway history table (e.g., `flyway_schema_history_auth`) — never use the default table name.

### API Path Convention

```
/api/v1/{service-name}/{resource}
```

### New Service Checklist

When adding a new microservice:
1. Add it as a module in the parent `pom.xml`
2. Add `application.yml` with all service configuration (datasource, eureka, flyway, etc.)
3. Add `application-dev.yml` with local dev overrides (DB port 5433)
4. Register with Eureka (add `spring-cloud-starter-netflix-eureka-client` dependency)
5. Add Flyway config with a service-specific history table
6. Add route entry in `api-gateway/src/main/resources/application.yml`
7. Add OpenAPI config for Swagger aggregation

---

## Key Files

| File | Purpose |
|------|---------|
| `pom.xml` | Parent POM, dependency management |
| `docker/docker-compose.yml` | Infrastructure services (Postgres, RabbitMQ, observability) |
| `docker/Dockerfile` | Shared multi-stage Docker build |
| `auth-service/src/main/resources/application.yml` | Auth service base config |
| `auth-service/src/main/resources/application-dev.yml` | Auth service dev overrides |
| `auth-service/src/main/java/com/ehospital/config/SecurityConfig.java` | Spring Security setup |
| `auth-service/src/main/java/com/ehospital/config/DatabaseInitializer.java` | Seeds 12 default roles |
| `auth-service/src/main/resources/db/migration/` | Flyway SQL migrations |

---

## Environment Variables

Defaults are set for local dev. Override as needed:

```bash
DB_HOST=localhost
DB_PORT=5433
DB_NAME=ehospital
DB_USERNAME=postgres
DB_PASSWORD=postgres
RABBITMQ_HOST=localhost
RABBITMQ_PORT=5672
JWT_SECRET=<your-jwt-secret>
REFRESH_SECRET=<your-refresh-secret>
```

Full reference: [`documents/06-configuration.md`](./documents/06-configuration.md)

---

## Architecture Rules

- **No direct service-to-service HTTP** — services communicate only through the API Gateway (or async via RabbitMQ for notifications).
- **Shared database, isolated migrations** — one PostgreSQL DB (`ehospital`), but each service owns its tables and manages them via Flyway independently.
- **Stateless** — no server-side sessions. JWT tokens carry identity.
- **Reactive Gateway** — the API Gateway uses WebFlux. Do not add blocking calls inside gateway filters.
- **Dev profile** — always use `dev` profile when running locally; it maps to Docker-exposed ports.

---

## Do Not

- Do not add secrets or credentials directly to `application.yml` — use environment variables.
- Do not use the default Flyway history table name — always specify a service-prefixed table in `FlywayConfig.java`.
- Do not use `spring.jpa.hibernate.ddl-auto=create` or `update` — Flyway manages the schema exclusively; set `ddl-auto=validate`.
- Do not push changes to `main` without verifying the service builds and starts successfully.
- Do not run microservices in Docker during development — run them locally with the `dev` profile for faster feedback.

---

## Observability URLs (Local)

| Tool | URL |
|------|-----|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Eureka Dashboard | http://localhost:8761 |
| Grafana | http://localhost:3000 |
| Jaeger | http://localhost:16686 |
| Prometheus | http://localhost:9090 |
| RabbitMQ UI | http://localhost:15672 |
| pgAdmin | http://localhost:5050 |
