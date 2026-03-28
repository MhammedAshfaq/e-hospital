# Services Reference

## Service Inventory

| Service | Port | Status | Dependencies |
|---------|------|--------|-------------|
| [Config Server](#1-config-server) | 8888 | Complete | Git repository |
| [Service Registry](#2-service-registry) | 8761 | Complete | — |
| [API Gateway](#3-api-gateway) | 8080 | Complete | Eureka, all services |
| [Auth Service](#4-auth-service) | 8081 | Complete | PostgreSQL, Eureka, Config Server |
| [User Service](#5-user-service) | 8082 | Scaffold | PostgreSQL, Eureka, Config Server |
| [Notification Service](#6-notification-service) | 8083 | Scaffold | PostgreSQL, RabbitMQ, Eureka, Config Server |

---

## 1. Config Server

**Port:** 8888
**Artifact:** `config-server`
**Main Class:** `com.ehospital.ConfigServerApplication`

### Purpose

Provides centralized, Git-backed configuration for all other microservices. Each service fetches its configuration from this server at startup, eliminating the need to maintain individual config files per service.

### Key Features

- Git-backed config with support for multiple branches/labels
- Profile-based config resolution (`dev`, `docker`, `prod`)
- Environment variable driven (no secrets in code)
- Force-pull on startup ensures fresh config

### Environment Variables

| Variable | Default | Purpose |
|----------|---------|---------|
| `CONFIG_GIT_URI` | `https://github.com/MhammedAshfaq/e-hospital-config-repo` | Git repo URL |
| `CONFIG_GIT_USERNAME` | — | Git username (for private repos) |
| `CONFIG_GIT_TOKEN` | — | Git personal access token |
| `CONFIG_GIT_DEFAULT_LABEL` | `dev` | Git branch/tag to use |

### Startup Order

Config Server must start **first** before any other service.

---

## 2. Service Registry

**Port:** 8761
**Artifact:** `service-registry`
**Main Class:** `com.ehospital.ServiceRegistryApplication`

### Purpose

Acts as the Eureka discovery server. All microservices register here on startup and query it to locate other services by name.

### Key Features

- Netflix Eureka Server
- Health-check dashboard at `http://localhost:8761`
- Heartbeat-based health monitoring
- Automatic deregistration of unhealthy instances

### Dashboard

`http://localhost:8761` — shows all registered service instances and their status.

### Startup Order

Must start **second**, immediately after Config Server.

---

## 3. API Gateway

**Port:** 8080
**Artifact:** `api-gateway`
**Main Class:** `com.ehospital.ApiGatewayApplication`

### Purpose

Single entry point for all external HTTP traffic. Handles routing, load balancing, resilience (circuit breaker + retry), and aggregated Swagger documentation.

### Key Features

- **Spring Cloud Gateway** (reactive, WebFlux)
- Route configuration loaded from Config Server
- Circuit Breaker via Resilience4j
- Retry filter for transient errors
- Aggregated Swagger UI with service dropdown
- Fallback controller for graceful degradation

### Package Structure

```
com.ehospital/
└── controller/
    └── FallbackController.java    # Returns structured error on circuit open
```

### Swagger Aggregation

Accessible at `http://localhost:8080/swagger-ui.html`

Switch between service APIs using the definition dropdown. Powered by SpringDoc OpenAPI's service-level `/v3/api-docs` endpoints proxied through the Gateway.

---

## 4. Auth Service

**Port:** 8081
**Artifact:** `auth-service`
**Main Class:** `com.ehospital.AuthServiceApplication`

### Purpose

Handles all authentication and authorization concerns: user registration, login, role assignment, and token management infrastructure.

### Key Features

- User registration with BCrypt password hashing
- Email + password login
- Role-based access control (12 predefined roles)
- Refresh token support (table-level)
- Password reset token infrastructure
- Flyway schema migration
- Stateless Spring Security (JWT-ready)

### Package Structure

```
com.ehospital/
├── api/
│   └── AuthController.java         # POST /register, POST /login
├── service/
│   └── AuthService.java            # Business logic
├── domain/
│   ├── User.java                   # User entity
│   └── Role.java                   # Role entity
├── repository/
│   ├── UserRepository.java
│   └── RoleRepository.java
├── dto/
│   ├── RegisterRequest.java
│   ├── LoginRequest.java
│   └── AuthResponse.java
└── config/
    ├── SecurityConfig.java         # BCrypt, stateless sessions
    ├── FlywayConfig.java           # Custom Flyway history table
    ├── OpenApiConfig.java          # Swagger config
    └── DatabaseInitializer.java    # Seeds default roles on startup
```

### Database Migration

File: `auth_20260222113224__table_set_up.sql`

Creates: `roles`, `permissions`, `role_permissions`, `users`, `refresh_tokens`, `password_reset_tokens`

### Swagger UI

`http://localhost:8081/swagger-ui/index.html`

---

## 5. User Service

**Port:** 8082
**Artifact:** `user-service`
**Main Class:** `com.ehospital.UserServiceApplication`

### Purpose

Will manage user profiles, staff records, and personnel data. Currently a scaffold with infrastructure in place.

### Current Status

Infrastructure complete (Flyway, OpenAPI, DB initializer configs). Business endpoints not yet implemented.

### Package Structure

```
com.ehospital/
├── config/
│   ├── FlywayConfig.java
│   ├── OpenApiConfig.java
│   └── DatabaseInitializer.java
└── UserServiceApplication.java
```

### Swagger UI

`http://localhost:8082/swagger-ui/index.html`

---

## 6. Notification Service

**Port:** 8083
**Artifact:** `notification-service`
**Main Class:** `com.ehospital.NotificationServiceApplication`

### Purpose

Multi-channel notification hub. Will handle email, SMS, push, and in-app notifications triggered by events from other services via RabbitMQ.

### Key Features (Planned)

- Spring Mail integration (SMTP/Gmail)
- RabbitMQ consumer for async event processing
- Template-based notification rendering
- Per-user notification preference management
- Notification delivery logs and audit trail

### Database Migration

File: `notification_20260222125716__notification_table.sql`

Creates: `notification_templates`, `notification_logs`, `notification_preferences`

### Environment Variables

| Variable | Default | Purpose |
|----------|---------|---------|
| `MAIL_HOST` | `smtp.gmail.com` | SMTP server |
| `MAIL_PORT` | `587` | SMTP port |
| `MAIL_USERNAME` | — | Sender email |
| `MAIL_PASSWORD` | — | SMTP password or app password |
| `RABBITMQ_HOST` | `localhost` | RabbitMQ host |
| `RABBITMQ_PORT` | `5672` | RabbitMQ AMQP port |

### Swagger UI

`http://localhost:8083/swagger-ui/index.html`

---

## Common Service Patterns

All services follow these shared conventions:

### Bootstrap Configuration

```yaml
server:
  port: <service-port>

spring:
  application:
    name: <service-name>
  config:
    import: configserver:${CONFIG_SERVER_URL:http://localhost:8888}
  cloud:
    config:
      fail-fast: true
```

### Flyway Naming Convention

```
{service}_{yyyyMMddHHmmss}__{description}.sql
```

Each service has its own Flyway schema history table to avoid conflicts in the shared database.

### Swagger / OpenAPI

Each service exposes:
- JSON spec: `/v3/api-docs`
- UI: `/swagger-ui/index.html`

The API Gateway aggregates all specs under: `http://localhost:8080/swagger-ui.html`

### Actuator Endpoints

All services expose Spring Actuator at `/actuator/**` for health checks and metrics.

---

[Back to Index](./index.md)
