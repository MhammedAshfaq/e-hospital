# E-Hospital Architecture Reference

## System Overview

```
┌─────────────────────────────────────────────────────────────┐
│                        Client / UI                          │
└────────────────────────────┬────────────────────────────────┘
                             │
                             ▼
                    ┌────────────────┐
                    │  API Gateway   │
                    │   (8080)       │
                    │   WebFlux      │
                    └────────┬───────┘
                             │
        ┌────────────────────┼────────────────────┐
        │                    │                    │
        ▼                    ▼                    ▼
   ┌─────────┐        ┌──────────┐        ┌──────────────┐
   │  Auth   │        │  User    │        │Notification  │
   │Service  │        │Service   │        │Service       │
   │(8081)   │        │(8082)    │        │(8083)        │
   └────┬────┘        └────┬─────┘        └──────┬───────┘
        │                  │                     │
        └──────────────────┼─────────────────────┘
                           │
                    ┌──────┴──────┐
                    │             │
                    ▼             ▼
           ┌──────────────┐  ┌──────────┐
           │  PostgreSQL  │  │ RabbitMQ │
           │   ehospital  │  │ (async)  │
           └──────────────┘  └──────────┘

Registry: Eureka (8761)
Config:   Config Server (8888)
```

---

## Service Interaction Pattern

### Request Flow (Synchronous)

```
Client HTTP Request
        │
        ▼
┌─────────────────────────┐
│   API Gateway           │  ← Single entry point
│  (port 8080)            │  ← Routes to correct service
│  WebFlux-based          │  ← Non-blocking
└─────────────┬───────────┘
              │
              ├─→ /api/v1/auth/*      ─→ Auth Service
              ├─→ /api/v1/user/*      ─→ User Service
              └─→ /api/v1/notification/* ─→ Notification Service

              ▼
        Service Logic (Spring MVC)
              │
              ▼
        Database Query (JPA/Hibernate)
              │
              ▼
        PostgreSQL
              │
              ▼
        Response back through gateway
              │
              ▼
        Client receives JSON
```

### Async Flow (Notifications)

```
Application Event
        │
        ▼
    Service publishes message to RabbitMQ
        │
        ▼
    ┌─────────────────────────┐
    │   RabbitMQ Queue        │  ← Message broker
    │  (reliable, persistent) │  ← Handles retries
    └────────────┬────────────┘
                 │
                 ▼
    Notification Service consumes
                 │
                 ▼
    Process notification
    (send email, SMS, etc.)
                 │
                 ▼
    Success or move to Dead Letter Queue
```

---

## Database Schema Organization

### Single Database, Per-Service Schema

```
PostgreSQL: "ehospital"

Schema 1: auth (managed by auth-service)
├── roles
├── permissions
├── users_auth
└── flyway_schema_history_auth

Schema 2: user (managed by user-service)
├── users
├── user_profiles
├── addresses
└── flyway_schema_history_user

Schema 3: notification (managed by notification-service)
├── notifications
├── notification_templates
├── notification_log
└── flyway_schema_history_notification
```

### Key Rules

✅ **Each service manages its own tables**
- auth-service creates auth_* tables
- user-service creates user_* tables
- notification-service creates notification_* tables

✅ **Flyway migrations are per-service**
- Location: `{service}/src/main/resources/db/migration/`
- Naming: `{service}_{timestamp}__{description}.sql`
- Example: `auth_20260222113224__create_roles_table.sql`

✅ **No shared transactions across services**
- If service A needs data from service B, call the API
- Don't create foreign keys across services
- Eventual consistency is acceptable

---

## API Endpoint Pattern

### Convention

```
/api/v1/{service-name}/{resource}
```

### Examples

```
GET    /api/v1/auth/login                    ← Login
POST   /api/v1/auth/logout                   ← Logout
GET    /api/v1/auth/validate-token           ← Verify JWT

GET    /api/v1/user/profile                  ← Get my profile
PUT    /api/v1/user/profile                  ← Update my profile
GET    /api/v1/user/{id}                     ← Get user by ID
POST   /api/v1/user/{id}/roles               ← Assign role to user

POST   /api/v1/notification/send-email       ← Send email
GET    /api/v1/notification/history          ← Get notification history
POST   /api/v1/notification/subscribe         ← Subscribe to notifications
```

### Authentication

All endpoints use **JWT tokens** (no server-side sessions):

```
Request:
GET /api/v1/user/profile
Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...

Response:
200 OK
{
  "id": "user-123",
  "name": "John Doe",
  "email": "john@hospital.com"
}
```

---

## Service Dependency Chain

### Startup Order (MUST BE THIS ORDER)

```
Step 1: Config Server (8888)
├── Reads configuration from Git repo
├── Provides config to all services
└── ALL services fail-fast if this is down

    ↓

Step 2: Service Registry (8761) - Eureka
├── Services register themselves
├── Provides service discovery
└── API Gateway routes to services

    ↓

Step 3: API Gateway (8080)
├── Routes requests to correct service
├── Performs load balancing
└── Single entry point for clients

    ↓

Step 4: Auth Service (8081)
├── Handles authentication
├── Issues JWT tokens
└── Validates credentials

    ↓

Step 5: User Service (8082)
├── Manages user profiles
├── May call Auth Service for permissions
└── Independent of Notification Service

    ↓

Step 6: Notification Service (8083)
├── Consumes RabbitMQ messages
├── Sends notifications (email, SMS)
└── Can fail independently (async)
```

### Why This Order?

1. **Config Server first** — everything else needs configuration
2. **Registry second** — services need to register
3. **Gateway third** — routes requests to registered services
4. **Auth fourth** — other services may need auth
5. **User fifth** — depends on auth
6. **Notification last** — async, optional for core functionality

---

## Configuration Management

### Three-Layer Configuration

```
┌─────────────────────────────────────┐
│  User Env Vars (runtime)            │  ← Takes precedence
│  (DB_HOST, DB_PASSWORD, etc.)       │
└─────────────────────────────────────┘
            ▲
            │ overrides
            │
┌─────────────────────────────────────┐
│  Config Server (Git-backed)         │  ← Centralized
│  (reads from Git repo)              │
│  http://localhost:8888              │
└─────────────────────────────────────┘
            ▲
            │ provides defaults
            │
┌─────────────────────────────────────┐
│  Bootstrap application.yml           │  ← Hardcoded
│  (in each service's resources/)     │
└─────────────────────────────────────┘
```

### How It Works

```
1. Service starts
   ↓
2. Reads bootstrap application.yml
   - Discovers Config Server URL
   - Sets spring.config.import = configserver://localhost:8888
   ↓
3. Connects to Config Server
   ↓
4. Config Server returns environment-specific config
   - application-prod.yml
   - application-dev.yml
   ↓
5. Service environment variables override everything
   ↓
6. Service starts with final merged configuration
```

### Environment Variables Needed

```bash
# Database (required)
DB_HOST=localhost
DB_PORT=5432
DB_NAME=ehospital
DB_USERNAME=<your-user>
DB_PASSWORD=<your-password>

# Config Server (required)
CONFIG_GIT_URI=https://github.com/your-org/config-repo.git
CONFIG_GIT_BRANCH=main

# RabbitMQ (for notifications)
RABBITMQ_HOST=localhost
RABBITMQ_PORT=5672
RABBITMQ_USERNAME=guest
RABBITMQ_PASSWORD=guest
```

---

## Build Process

### Maven Multi-Module

```
pom.xml (parent)
├── Defines versions
├── Manages dependencies
└── Aggregates all modules

Modules:
├── config-server
├── service-registry
├── api-gateway
├── auth-service
│   ├── pom.xml
│   ├── src/main/java (Spring MVC, JPA, etc.)
│   ├── src/test/java (unit & integration tests)
│   └── src/main/resources/db/migration/ (Flyway)
├── user-service (similar structure)
└── notification-service (similar structure)
```

### Build Commands

```bash
# Build everything
./mvnw clean install

# Build one service only
./mvnw clean install -pl auth-service

# Package for Docker (skip tests for speed)
./mvnw clean package -DskipTests

# Run tests for one service
./mvnw test -pl auth-service

# Run a service locally
./mvnw spring-boot:run -pl auth-service
```

### Docker Build

```dockerfile
# Single multi-stage Dockerfile for all services
FROM maven:3.9.0-eclipse-temurin-21 AS builder
COPY . /app
RUN mvn clean package -DskipTests

FROM eclipse-temurin:21-jdk
COPY --from=builder /app/{service}/target/*.jar app.jar
ENTRYPOINT ["java", "-jar", "app.jar"]
```

---

## Deployment Architecture

### Local Development

```
Docker Compose (docker-compose.yml)
├── PostgreSQL 16
├── RabbitMQ
└── (Services started manually via ./mvnw)
```

### Production (Example)

```
Kubernetes Cluster
├── ConfigMap (Config Server)
├── Secret (DB credentials, JWT keys)
├── Service: config-server
├── Service: service-registry
├── Service: api-gateway (LoadBalancer)
├── Service: auth-service (3 replicas)
├── Service: user-service (3 replicas)
├── Service: notification-service (2 replicas)
├── PostgreSQL (managed database)
└── RabbitMQ (managed service or StatefulSet)
```

---

## Architecture Constraints & Rules

| Constraint | Reason | Implication |
|-----------|--------|-------------|
| **No direct service-to-service HTTP** | Reduce coupling, enforce API patterns | Services call through gateway |
| **Shared database, per-service schema** | Single source of truth, simple backup | Each service owns its tables |
| **JWT stateless authentication** | Horizontal scaling, no session store | Tokens carry identity |
| **Flyway manages schema** | Immutable migrations, version control | Never use `ddl-auto=create` |
| **Config Server is mandatory** | Centralized configuration, no rebuilds | Crashes with `fail-fast: true` |
| **Async via RabbitMQ** | Decoupled services, reliable delivery | Notifications are eventually consistent |
| **Gateway uses WebFlux** | Non-blocking, high concurrency | No blocking calls in gateway filters |

---

## Observability & Monitoring

### Built-in Tools

| Tool | Purpose | Port | URL |
|------|---------|------|-----|
| **Swagger UI** | API Documentation | 8080 | http://localhost:8080/swagger-ui.html |
| **Eureka Dashboard** | Service Registry | 8761 | http://localhost:8761 |
| **Grafana** | Metrics & Dashboards | 3000 | http://localhost:3000 |
| **Prometheus** | Metrics Collection | 9090 | http://localhost:9090 |
| **Jaeger** | Distributed Tracing | 16686 | http://localhost:16686 |
| **RabbitMQ UI** | Message Broker | 15672 | http://localhost:15672 |
| **pgAdmin** | Database Client | 5050 | http://localhost:5050 |

### How to Monitor

1. **API calls** → Swagger UI (test endpoints)
2. **Service health** → Eureka Dashboard (registered services)
3. **Performance** → Grafana (CPU, memory, response times)
4. **Errors** → Jaeger (trace requests across services)
5. **Messages** → RabbitMQ UI (queue depth, delivery rate)
6. **Database** → pgAdmin (query performance, table sizes)

---

## Troubleshooting Quick Guide

### "Config Server won't start"
```
Error: Connection refused to http://localhost:8888

Fix:
1. Check port is free: lsof -i :8888
2. Verify CONFIG_GIT_URI env var is set and valid
3. Check Git repo is accessible
4. Review logs: ./mvnw spring-boot:run -pl config-server
```

### "Services don't register with Eureka"
```
Error: No instances available for service

Fix:
1. Ensure service-registry is running on 8761
2. Check spring.application.name in application.yml
3. Verify spring-cloud-starter-netflix-eureka-client is added
4. Check logs for connection errors
```

### "Database migrations don't run"
```
Error: Table already exists / Migration not found

Fix:
1. Verify file naming: {service}_{timestamp}__{description}.sql
2. Check location: {service}/src/main/resources/db/migration/
3. Verify Flyway config specifies service-specific history table
4. Don't manually create tables (Flyway owns this)
```

### "API calls fail with 404"
```
Error: Endpoint not found

Fix:
1. Verify endpoint path: /api/v1/{service}/{resource}
2. Check service is registered in Eureka (8761)
3. Check API Gateway route exists
4. Test directly: curl http://localhost:8081/api/v1/auth/...
```

---

## Key Files Reference

| File | Purpose |
|------|---------|
| `pom.xml` | Parent POM, version management |
| `CLAUDE.md` | Project rules & conventions |
| `.claude/settings.json` | Claude Code permissions & hooks |
| `docker/docker-compose.yml` | Local dev orchestration |
| `docker/Dockerfile` | Multi-stage build for all services |
| `{service}/application.yml` | Bootstrap configuration |
| `{service}/db/migration/*.sql` | Flyway migrations |
| `documents/` | Full architecture docs |

---

**This reference matches the actual e-hospital architecture as of 2026-03-28**
