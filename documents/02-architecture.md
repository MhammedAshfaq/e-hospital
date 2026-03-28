# System Architecture

## High-Level Overview

```
                        ┌─────────────────────────────────────────┐
                        │             Config Server                │
                        │          (Git-backed config)             │
                        │            Port 8888                     │
                        └─────────────┬───────────────────────────┘
                                      │ provides config to all services
                                      │
┌──────────────────────────────────────▼─────────────────────────────────────────┐
│                          Service Registry (Eureka)                              │
│                               Port 8761                                         │
│         All services register here and discover each other by name              │
└──────────────────────────────────────┬─────────────────────────────────────────┘
                                       │ lb:// discovery
                                       │
              ┌────────────────────────▼────────────────────────┐
              │                  API Gateway                     │
              │          Port 8080 (single entry point)          │
              │   Circuit Breaker · Retry · Swagger Aggregation  │
              └───────────┬──────────────┬──────────────┬────────┘
                          │              │              │
               ┌──────────▼──┐  ┌───────▼───┐  ┌──────▼────────────┐
               │ auth-service│  │user-service│  │notification-service│
               │  Port 8081  │  │ Port 8082  │  │    Port 8083       │
               └─────────────┘  └───────────┘  └────────────────────┘
                          │              │              │
                          └──────────────┴──────────────┘
                                         │
                              ┌──────────▼──────────┐
                              │    PostgreSQL 16     │
                              │  Database: ehospital │
                              │     Port 5432        │
                              └─────────────────────-┘
```

---

## Request Flow

1. Client sends HTTP request to **API Gateway** (`http://localhost:8080`)
2. Gateway looks up the target service in **Eureka** using `lb://service-name`
3. Gateway applies filters: circuit breaker, retry, path rewriting
4. Request is forwarded to the target microservice
5. Service connects to **PostgreSQL** via JPA/HikariCP
6. Response is returned through the Gateway to the client

---

## Multi-Tenant Architecture

The platform supports multiple independent hospital organizations on a single deployment.

```
SaaS Platform (E-Hospital)
│
├── SUPER_ADMIN          ← Platform administrator
├── SUB_ADMIN            ← Platform sub-administrator
│
├── Tenant A  (Hospital Org)
│   ├── TENANT_ADMIN
│   ├── Branch 1  (Main Campus)
│   │   ├── BRANCH_ADMIN
│   │   ├── DOCTOR
│   │   ├── NURSE
│   │   ├── RECEPTIONIST
│   │   ├── PHARMACIST
│   │   ├── RADIOLOGIST
│   │   ├── LAB_TECHNICIAN
│   │   ├── ACCOUNTANT
│   │   └── PATIENT
│   └── Branch N  (Other Campus)
│
└── Tenant N  (Another Hospital Org)
```

### Tenant Isolation

Each database record carries `tenant_id` and `branch_id` fields to isolate data between:
- Different hospital organizations (tenant-level isolation)
- Different branches of the same hospital (branch-level isolation)

---

## Service Discovery

All services use **Netflix Eureka** for dynamic discovery:

- Each service registers on startup with its name (e.g., `auth-service`)
- The API Gateway routes using load-balanced URIs: `lb://auth-service`
- Heartbeats keep registrations alive; unhealthy instances are removed automatically

```yaml
# Each service bootstrap config
eureka:
  client:
    service-url:
      defaultZone: ${EUREKA_SERVER_URL:http://localhost:8761/eureka}
```

---

## Configuration Management

Centralized configuration via **Spring Cloud Config Server** backed by a Git repository:

```
Git Repo (config files)
        │
        ▼
  Config Server (8888)
        │
        ├── api-gateway
        ├── auth-service
        ├── user-service
        └── notification-service
```

Each service fetches its config at startup:

```yaml
spring:
  config:
    import: configserver:${CONFIG_SERVER_URL:http://localhost:8888}
  cloud:
    config:
      fail-fast: true
```

Profile-specific configs follow the pattern: `{service}-{profile}.yml`
- `application.yml` — shared defaults
- `application-docker.yml` — Docker environment overrides
- `application-dev.yml` — local dev overrides

---

## API Gateway Routing

| Path Pattern | Target Service | Filters |
|-------------|---------------|---------|
| `/api/v1/auth/**` | `lb://auth-service` | Circuit Breaker |
| `/api/v1/users/**` | `lb://user-service` | Circuit Breaker, Retry |
| `/api/v1/notifications/**` | `lb://notification-service` | Circuit Breaker, Retry |
| `/auth-service/v3/api-docs` | `lb://auth-service` | — |
| `/user-service/v3/api-docs` | `lb://user-service` | — |
| `/notification-service/v3/api-docs` | `lb://notification-service` | — |

### Resilience Patterns

- **Circuit Breaker (Resilience4j):** Stops routing to a failing service; returns fallback response
- **Retry:** Automatically retries transient failures before circuit opens
- **Fallback Controller:** Returns a structured error response when circuit is open

---

## Messaging (Async)

**RabbitMQ** is used by the Notification Service for asynchronous event processing:

```
Other Services → RabbitMQ exchange → Notification Service
                                      ├── Email channel
                                      ├── SMS channel
                                      └── Push channel
```

---

## Observability Stack

All services are instrumented with **OpenTelemetry** (via Java agent injected at Docker startup):

| Signal | Tool | Purpose |
|--------|------|---------|
| Traces | Jaeger | Distributed request tracing across services |
| Metrics | Prometheus + Micrometer | JVM, HTTP, DB connection pool metrics |
| Dashboards | Grafana | Visualization of Prometheus + Loki data |
| Logs | Loki + Promtail | Centralized log aggregation |
| Alerts | Alertmanager | Routing alerts from Prometheus rules |

---

## Technology Decision Log

| Decision | Choice | Reason |
|----------|--------|--------|
| Reactive Gateway | Spring Cloud Gateway (WebFlux) | Non-blocking, handles high concurrency |
| Single DB, multiple services | Shared PostgreSQL schema | Simplifies ops for early-stage; services use Flyway namespacing |
| External config via Git | Spring Cloud Config | Version-controlled, profile-aware, no service restart needed for some changes |
| Stateless sessions | JWT (JJWT) | Scales horizontally without sticky sessions |

---

[Back to Index](./index.md)
