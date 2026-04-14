# E-Hospital Documentation

> A cloud-native, multi-tenant Hospital Management SaaS platform built on Spring Boot microservices.

---

## Documentation Index

| # | Document | Description |
|---|----------|-------------|
| 1 | [Project Overview](./01-project-overview.md) | Goals, tech stack, module summary |
| 2 | [System Architecture](./02-architecture.md) | Microservices design, multi-tenant model, communication patterns |
| 3 | [Services Reference](./03-services.md) | Per-service deep-dive (ports, features, package structure) |
| 4 | [API Reference](./04-api-reference.md) | All HTTP endpoints with request/response examples |
| 5 | [Database Schema](./05-database-schema.md) | Tables, columns, indexes, migration strategy |
| 6 | [Configuration Guide](./06-configuration.md) | Config Server, environment variables, profiles |
| 7 | [Security & Auth](./07-security.md) | Roles, RBAC, JWT, BCrypt, Spring Security setup |
| 8 | [Deployment Guide](./08-deployment.md) | Docker Compose, build commands, observability stack |
| 9 | [Auth System Plan](./09-auth-system-plan.md) | JWT design, DB schema, scopes, phases for full auth implementation |
| 10 | [Auth Request Lifecycle](./10-auth-request-lifecycle.md) | Login → JWT → session/device validation → logout; filters and config |

---

## Quick Start

```bash
# 1. Start infrastructure (PostgreSQL, RabbitMQ, monitoring)
cd docker && docker compose up -d postgres rabbitmq jaeger prometheus grafana

# 2. Run services in order
./mvnw spring-boot:run -pl config-server
./mvnw spring-boot:run -pl service-registry
./mvnw spring-boot:run -pl api-gateway
./mvnw spring-boot:run -pl auth-service
./mvnw spring-boot:run -pl user-service
./mvnw spring-boot:run -pl notification-service
```

## Key URLs

| Service | URL |
|---------|-----|
| API Gateway (Swagger) | http://localhost:8080/swagger-ui.html |
| Service Registry (Eureka) | http://localhost:8761 |
| Config Server | http://localhost:8888 |
| Auth Service (Swagger) | http://localhost:8081/swagger-ui/index.html |
| Grafana | http://localhost:3000 |
| Jaeger | http://localhost:16686 |
| Prometheus | http://localhost:9090 |
| RabbitMQ Management | http://localhost:15672 |
| pgAdmin | http://localhost:5050 |

---

*Last updated: 2026-03-28*
