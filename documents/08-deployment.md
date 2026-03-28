# Deployment Guide

## Prerequisites

| Tool | Minimum Version | Purpose |
|------|----------------|---------|
| Java | 21 | Runtime and build |
| Maven | 3.9+ | Build tool (or use included `./mvnw`) |
| Docker | 24+ | Container runtime |
| Docker Compose | V2 | Multi-container orchestration |
| Git | — | Source and config repo |

---

## Local Development (Without Docker)

### 1. Start Infrastructure Services

You still need PostgreSQL and RabbitMQ. The fastest way:

```bash
cd docker
docker compose up -d postgres rabbitmq
```

### 2. Set Environment Variables

```bash
export DB_HOST=localhost
export DB_PORT=5432
export DB_NAME=ehospital
export DB_USERNAME=your_user
export DB_PASSWORD=your_password
export CONFIG_GIT_URI=https://github.com/your-org/e-hospital-config-repo
```

### 3. Start Services in Order

Each service must start after its dependencies. Open a terminal per service:

```bash
# Terminal 1 — Config Server (start first)
./mvnw spring-boot:run -pl config-server

# Terminal 2 — Service Registry (after Config Server is up)
./mvnw spring-boot:run -pl service-registry

# Terminal 3 — API Gateway (after Eureka is up)
./mvnw spring-boot:run -pl api-gateway

# Terminal 4+ — Business services (in any order)
./mvnw spring-boot:run -pl auth-service
./mvnw spring-boot:run -pl user-service
./mvnw spring-boot:run -pl notification-service
```

### 4. Verify

- Eureka Dashboard: http://localhost:8761
- Swagger UI: http://localhost:8080/swagger-ui.html

---

## Docker Compose (Full Stack)

The `docker/docker-compose.yml` file starts all services and infrastructure together.

### Build All JARs First

```bash
./mvnw clean package -DskipTests
```

### Start Everything

```bash
cd docker
docker compose up -d
```

### Start Only Infrastructure

```bash
cd docker
docker compose up -d postgres rabbitmq jaeger prometheus grafana loki alertmanager pgadmin
```

### Check Service Health

```bash
docker compose ps
docker compose logs -f auth-service
```

### Stop Everything

```bash
docker compose down
```

### Stop and Remove Volumes (full reset)

```bash
docker compose down -v
```

---

## Docker Infrastructure Services

| Service | Image | Port(s) | Purpose |
|---------|-------|---------|---------|
| `postgres` | postgres:16-alpine | 5432 | Primary database |
| `pgadmin` | dpage/pgadmin4 | 5050 | PostgreSQL web UI |
| `rabbitmq` | rabbitmq:3.13-management | 5672, 15672 | Message broker |
| `jaeger` | jaegertracing/all-in-one | 16686, 4317, 4318 | Distributed tracing |
| `prometheus` | prom/prometheus | 9090 | Metrics collection |
| `alertmanager` | prom/alertmanager | 9093 | Alert routing |
| `loki` | grafana/loki | 3100 | Log aggregation |
| `promtail` | grafana/promtail | — | Log shipper (no UI) |
| `grafana` | grafana/grafana | 3000 | Dashboards |

---

## Dockerfile

All microservices use a shared multi-stage `Dockerfile`:

```dockerfile
# Stage 1: Build
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
ARG MODULE_NAME
COPY ${MODULE_NAME}/target/${APP_JAR} app.jar
RUN java -Djarmode=layertools -jar app.jar extract

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# OpenTelemetry Java agent for distributed tracing
COPY --from=builder /app/dependencies/ ./
COPY --from=builder /app/spring-boot-loader/ ./
COPY --from=builder /app/snapshot-dependencies/ ./
COPY --from=builder /app/application/ ./
EXPOSE ${APP_PORT}
ENTRYPOINT ["java", "-javaagent:/otel-agent.jar", "org.springframework.boot.loader.launch.JarLauncher"]
```

**Build arguments:**

| Arg | Description |
|-----|-------------|
| `MODULE_NAME` | Maven module folder name (e.g., `auth-service`) |
| `APP_JAR` | JAR filename (e.g., `auth-service-0.0.1-SNAPSHOT.jar`) |
| `APP_PORT` | Service port (e.g., `8081`) |

---

## Maven Commands Reference

| Command | Description |
|---------|-------------|
| `./mvnw clean install` | Build all modules |
| `./mvnw clean package -DskipTests` | Package JARs (skip tests) |
| `./mvnw clean install -pl auth-service` | Build a specific module |
| `./mvnw spring-boot:run -pl auth-service` | Run a specific service |
| `./mvnw test -pl auth-service` | Run tests for a specific module |
| `./mvnw dependency:tree -pl auth-service` | Show dependency tree |

---

## Service Startup Order

```
1. Config Server     (8888)   — must be first
2. Service Registry  (8761)   — must be second
3. API Gateway       (8080)   — after Eureka
4. Auth Service      (8081)   — any order after step 3
5. User Service      (8082)   — any order after step 3
6. Notification Svc  (8083)   — any order after step 3
```

In Docker Compose, `depends_on` with `healthcheck` enforces this order automatically.

---

## Observability Setup

### Jaeger (Distributed Tracing)

- UI: http://localhost:16686
- All services send traces via OpenTelemetry OTLP exporter
- Java agent is injected at container startup via `JAVA_TOOL_OPTIONS`

### Prometheus (Metrics)

- UI: http://localhost:9090
- Scrapes `/actuator/prometheus` from each service
- Configured via `prometheus.yml` in `docker/`

### Grafana (Dashboards)

- UI: http://localhost:3000
- Default credentials: `admin` / `admin`
- Pre-configured datasources: Prometheus + Loki

### Loki (Log Aggregation)

- Promtail ships container logs from Docker to Loki
- Query logs in Grafana → Explore → Loki datasource

### Alertmanager

- UI: http://localhost:9093
- Receives alerts from Prometheus rules
- Configure notification channels (email, Slack, PagerDuty) in `alertmanager.yml`

---

## Health Checks

Each service exposes Spring Actuator endpoints:

| Endpoint | Description |
|----------|-------------|
| `GET /actuator/health` | Service health (UP/DOWN) |
| `GET /actuator/info` | App info (version, name) |
| `GET /actuator/metrics` | Available metrics list |
| `GET /actuator/prometheus` | Prometheus-format metrics |

**Via Gateway:**

```
http://localhost:8080/actuator/health
```

**Direct:**

```
http://localhost:8081/actuator/health   # auth-service
http://localhost:8082/actuator/health   # user-service
http://localhost:8083/actuator/health   # notification-service
```

---

## Environment-Specific Notes

### Local Development

- Use `application-dev.yml` profile
- Config Server can point to local filesystem or a private Git repo
- Set `CONFIG_GIT_DEFAULT_LABEL=dev`

### Docker Compose

- Active profile: `docker` (`SPRING_PROFILES_ACTIVE=docker`)
- Services communicate via Docker network using service names as hostnames
- `DB_HOST=postgres`, `RABBITMQ_HOST=rabbitmq`, etc.

### Production

- Use a managed PostgreSQL (e.g., AWS RDS)
- Use a managed RabbitMQ (e.g., CloudAMQP or Amazon MQ)
- Use a managed Config Server with a private Git repo
- Enable HTTPS at the API Gateway level (TLS termination)
- Set `SPRING_PROFILES_ACTIVE=prod`
- Use secrets management (Vault, AWS Secrets Manager) for credentials

---

[Back to Index](./index.md)
