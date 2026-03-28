# Claude Docs — Architecture Decisions & Workflows

This directory contains Claude Code workflows, decision logs, and architectural guides specific to the e-hospital project.

## What Goes Here?

Unlike `/documents/` (product documentation), this directory holds:
- **Claude-specific workflows** — how Claude should approach tasks
- **Architectural decisions** — ADRs (Architecture Decision Records) for Claude to reference
- **Domain knowledge** — project patterns, conventions, best practices
- **Integration guides** — how Claude works with the e-hospital infrastructure

## Directory Structure

```
.claude/docs/
├── README.md                    (this file)
├── ARCHITECTURE.md              (system design, service interactions)
├── DECISIONS.md                 (why certain choices were made)
├── TESTING-STRATEGY.md          (how to test the system)
├── DEPLOYMENT.md                (how to build & deploy services)
└── TROUBLESHOOTING.md           (common issues & fixes)
```

## Key Documents

### CLAUDE.md (Project Root)
The **brain** of this project. Contains:
- Build commands
- Service startup order
- Module structure
- Naming conventions
- Key files & locations
- Architecture rules
- Observability URLs

→ **Claude reads this automatically on startup**

### Architecture Reference

The e-hospital system uses:
- **Java 21 + Spring Boot 4.0.3** — microservices framework
- **Spring Cloud 2025.1.1** — distributed system patterns
- **PostgreSQL 16** — shared database, per-service schema
- **RabbitMQ** — async messaging for notifications
- **Docker Compose** — local dev orchestration
- **Eureka** — service registry (Spring Cloud)
- **Config Server** — centralized configuration (Git-backed)
- **API Gateway** — WebFlux-based routing

### Service Dependencies

```
config-server (port 8888)
    ↓
service-registry (8761)
    ↓
api-gateway (8080)
    ├→ auth-service (8081)
    ├→ user-service (8082)
    └→ notification-service (8083)
```

**Rule:** Start services in this order.

### Database

- **Single DB:** `ehospital` (PostgreSQL)
- **Per-service migrations:** Each service manages its own tables via Flyway
- **No shared transactions:** Services are independent; use API calls for cross-service work
- **Naming:** `{service}_{timestamp}__{description}.sql`

Example:
```sql
-- auth_20260222113224__table_set_up.sql
-- notification_20260222125716__notification_table.sql
```

### Configuration

All services read from **Config Server**, which pulls from a Git repo.

- Never hardcode secrets in YAML → use environment variables
- Each service has `fail-fast: true` → crashes if Config Server unreachable
- Bootstrap config lives in `{service}/src/main/resources/application.yml`

### Key Constraints (Architecture Rules)

| Rule | Why |
|------|-----|
| No direct service-to-service HTTP | Keep coupling low; use gateway |
| JWT stateless auth | Scales without sessions |
| No `ddl-auto=create/update` | Flyway manages schema |
| Reactive gateway (WebFlux) | Async, non-blocking HTTP |
| RabbitMQ for notifications | Decouples services, handles retries |

## Common Tasks

### How do I...

**...start the system locally?**
1. `docker compose up -d postgres rabbitmq` (from `docker/`)
2. Start services in order (CLAUDE.md has commands)
3. Test via Swagger: `http://localhost:8080/swagger-ui.html`

**...add a new service?**
See New Service Checklist in CLAUDE.md

**...add a database migration?**
1. Create file: `{service}_{timestamp}__{description}.sql`
2. Place in `{service}/src/main/resources/db/migration/`
3. Flyway auto-detects on startup

**...find API endpoints?**
All endpoints follow: `/api/v1/{service-name}/{resource}`
Example: `/api/v1/auth/login`, `/api/v1/user/profile`

**...debug a failing service?**
1. Check Config Server is running (8888)
2. Check service registry is running (8761)
3. Check logs: `./mvnw spring-boot:run -pl {service}` (local run)
4. Check Eureka dashboard: `http://localhost:8761`

## Decision Log

### Why Spring Cloud Config Server?
- Centralized, Git-backed configuration
- No rebuilds for config changes
- Team can manage configs without code deploys
- Integrates with Spring Boot lifecycle

### Why Shared Database?
- Simpler to manage (one DB, one backup strategy)
- Single source of truth
- Transactions between services possible (when needed)
- **Caveat:** Services must own their schema; migrations are per-service

### Why RabbitMQ for Notifications?
- Async, non-blocking
- Dead-letter queues for failed messages
- Retries handled by message broker, not code
- Scales independently of main services

### Why Eureka + API Gateway?
- Dynamic service discovery (services register on startup)
- Load balancing out of the box
- Health checks automatic
- API Gateway provides single entry point

## Testing Strategy

### Unit Tests
- Test individual service components (repositories, services, controllers)
- Mock external dependencies
- Run before committing

### Integration Tests
- Test service + database together
- Use testcontainers or Docker for DB
- Run after unit tests pass

### API Tests
- Test full request → response (e.g., `/api/v1/auth/login`)
- Test via gateway (port 8080)
- Use Swagger/Postman

### System Tests
- Start all services locally
- Test cross-service workflows
- Manual testing via UI/Swagger

See `TESTING-STRATEGY.md` for detailed test commands.

## Next Steps

1. **Read CLAUDE.md** (project brain)
2. **Read documents/** (product architecture)
3. **Review architecture diagrams** (in documents/)
4. **Explore `/skills` ** (available workflows)
5. **Check `/hooks` ** (automation guardrails)

## Quick Reference

| Tool | Purpose | URL (Local) |
|------|---------|------------|
| Swagger UI | API Explorer | http://localhost:8080/swagger-ui.html |
| Eureka | Service Registry | http://localhost:8761 |
| Grafana | Metrics & Dashboards | http://localhost:3000 |
| Jaeger | Distributed Tracing | http://localhost:16686 |
| Prometheus | Metrics Collection | http://localhost:9090 |
| RabbitMQ | Message Broker UI | http://localhost:15672 |
| pgAdmin | Database Client | http://localhost:5050 |

## Questions?

Refer to:
- **CLAUDE.md** — project-specific rules & setup
- **documents/** — full architecture & design docs
- **README.md** (project root) — overview
