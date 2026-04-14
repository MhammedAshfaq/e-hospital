# Docker Run Guide

## Start All Services

From project root:

```bash
export CONFIG_GIT_URI=https://github.com/MhammedAshfaq/e-hospital-config-repo
export CONFIG_GIT_USERNAME=<your-github-username>
export CONFIG_GIT_TOKEN=<your-github-token>
export CONFIG_GIT_DEFAULT_LABEL=dev
docker compose -f docker/docker-compose.yml up --build -d
```

## Rebuild With Cleared Cache

Use this when you want a fresh image build without Docker layer cache:

```bash
export CONFIG_GIT_URI=https://github.com/MhammedAshfaq/e-hospital-config-repo
export CONFIG_GIT_USERNAME=<your-github-username>
export CONFIG_GIT_TOKEN=<your-github-token>
export CONFIG_GIT_DEFAULT_LABEL=dev
docker compose -f docker/docker-compose.yml down
docker compose -f docker/docker-compose.yml build --no-cache
docker compose -f docker/docker-compose.yml up -d
```

## View Logs

```bash
docker compose -f docker/docker-compose.yml logs -f
```

## Stop and Remove

```bash
docker compose -f docker/docker-compose.yml down
```

## Stop and Remove + Database Volume

```bash
docker compose -f docker/docker-compose.yml down -v
```

## Useful URLs

- Eureka Dashboard: `http://localhost:8761`
- Gateway Swagger: `http://localhost:8080/swagger-ui.html`
- Auth Swagger: `http://localhost:8081/swagger-ui/index.html`
- User Swagger: `http://localhost:8082/swagger-ui/index.html`
- Notification Swagger: `http://localhost:8083/swagger-ui/index.html`
- RabbitMQ Management: `http://localhost:15672` (`guest/guest`)
- pgAdmin (PostgreSQL UI): `http://localhost:5050` (`admin@ehospital.com` / `admin123`)
- Jaeger UI (Tracing): `http://localhost:16686`
- Prometheus (Metrics): `http://localhost:9090`
- Grafana (Dashboards): `http://localhost:3000` (`admin/admin`)
- Loki API (Logs): `http://localhost:3100`
- Alertmanager (Alerts): `http://localhost:9093`
- Config Server: `http://localhost:8888`

## Private Config Repo Note

If your Git config repository is private, `CONFIG_GIT_USERNAME` and `CONFIG_GIT_TOKEN` are required.
Do not hardcode token values in files; keep them as environment variables only.

## Connect PostgreSQL in pgAdmin

After opening pgAdmin, create a new server with:

- Name: `ehospital-postgres`
- Host name/address: `postgres`
- Port: `5432`
- Maintenance database: `ehospital`
- Username: `postgres`
- Password: `postgres`

## Timezone (UTC)

The Docker Postgres container is configured to run with `timezone=UTC`, so timestamps stored as `TIMESTAMPTZ`
will be displayed in UTC by default.
