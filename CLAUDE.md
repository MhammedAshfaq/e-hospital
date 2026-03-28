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

# Package JARs for Docker (skip tests)
./mvnw clean package -DskipTests

# Run a specific service locally
./mvnw spring-boot:run -pl auth-service

# Run tests for a specific module
./mvnw test -pl auth-service
```

---

## Service Startup Order

Always start in this order — each service depends on the one above it:

```
1. config-server      (port 8888)
2. service-registry   (port 8761)
3. api-gateway        (port 8080)
4. auth-service       (port 8081)
5. user-service       (port 8082)
6. notification-service (port 8083)
```

Start infrastructure first:
```bash
cd docker && docker compose up -d postgres rabbitmq
```

---

## Module Structure

```
e-hospital/
├── pom.xml                        # Parent POM — groupId: com.ehospital
├── config-server/
├── service-registry/
├── api-gateway/
├── auth-service/
├── user-service/
├── notification-service/
├── docker/
│   ├── docker-compose.yml
│   └── Dockerfile                 # Shared multi-stage build for all services
├── e-hospital-config-repo-sample/ # Template configs — copy to your own Git repo
└── documents/                     # Project documentation
```

---

## Conventions

### Java Package

All services use `com.ehospital` as the base package.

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
2. Add bootstrap `application.yml` with `spring.config.import` pointing to Config Server
3. Register with Eureka (add `spring-cloud-starter-netflix-eureka-client` dependency)
4. Add Flyway config with a service-specific history table
5. Add route entry in `api-gateway.yml` in the config repo
6. Add OpenAPI config for Swagger aggregation
7. Add service to `docker/docker-compose.yml`

---

## Key Files

| File | Purpose |
|------|---------|
| `pom.xml` | Parent POM, dependency management |
| `docker/docker-compose.yml` | Full stack orchestration |
| `docker/Dockerfile` | Shared multi-stage Docker build |
| `auth-service/src/main/resources/application.yml` | Auth service bootstrap config |
| `auth-service/src/main/java/com/ehospital/config/SecurityConfig.java` | Spring Security setup |
| `auth-service/src/main/java/com/ehospital/config/DatabaseInitializer.java` | Seeds 12 default roles |
| `auth-service/src/main/resources/db/migration/` | Flyway SQL migrations |
| `e-hospital-config-repo-sample/` | Template YAML configs for the Git-backed config repo |

---

## Environment Variables

Minimum required to run locally:

```bash
DB_HOST=localhost
DB_PORT=5432
DB_NAME=ehospital
DB_USERNAME=<your-db-user>
DB_PASSWORD=<your-db-password>
CONFIG_GIT_URI=<your-config-repo-git-url>
```

Full reference: [`documents/06-configuration.md`](./documents/06-configuration.md)

---

## Architecture Rules

- **Config Server first** — all services use `fail-fast: true`; they crash on startup if Config Server is unreachable. This is intentional.
- **No direct service-to-service HTTP** — services communicate only through the API Gateway (or async via RabbitMQ for notifications).
- **Shared database, isolated migrations** — one PostgreSQL DB (`ehospital`), but each service owns its tables and manages them via Flyway independently.
- **Stateless** — no server-side sessions. JWT tokens carry identity.
- **Reactive Gateway** — the API Gateway uses WebFlux. Do not add blocking calls inside gateway filters.

---

## Do Not

- Do not add secrets or credentials directly to `application.yml` — use environment variables resolved via Config Server.
- Do not use the default Flyway history table name — always specify a service-prefixed table in `FlywayConfig.java`.
- Do not use `spring.jpa.hibernate.ddl-auto=create` or `update` — Flyway manages the schema exclusively; set `ddl-auto=validate`.
- Do not push changes to `main` without verifying the service builds and starts successfully.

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
