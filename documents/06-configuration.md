# Configuration Guide

## Overview

Configuration is managed centrally via **Spring Cloud Config Server** backed by a Git repository. Services fetch their configuration at startup — there are no per-service `.properties` files with secrets or environment-specific values.

---

## Configuration Layers

```
┌─────────────────────────────────────────────────┐
│   Git Config Repository                         │
│   ├── application.yml          (shared defaults)│
│   ├── application-docker.yml   (Docker profile) │
│   ├── application-dev.yml      (Dev profile)    │
│   ├── auth-service.yml                          │
│   ├── auth-service-docker.yml                   │
│   └── ...                                       │
└───────────────────┬─────────────────────────────┘
                    │ pulled by
                    ▼
        Config Server (Port 8888)
                    │ serves to
                    ▼
        Microservices (at startup)
                    │ override with
                    ▼
        Environment Variables (Docker / OS)
```

### Resolution Priority (highest → lowest)

1. Environment variables (set in `docker-compose.yml` or OS shell)
2. Service-specific profile config (e.g., `auth-service-docker.yml`)
3. Shared profile config (e.g., `application-docker.yml`)
4. Service-specific base config (e.g., `auth-service.yml`)
5. Shared base config (`application.yml`)

---

## Config Server Setup

### Environment Variables

| Variable | Default | Required | Description |
|----------|---------|----------|-------------|
| `CONFIG_GIT_URI` | `https://github.com/MhammedAshfaq/e-hospital-config-repo` | Yes | Git repo URL |
| `CONFIG_GIT_USERNAME` | — | Only for private repos | Git username |
| `CONFIG_GIT_TOKEN` | — | Only for private repos | Personal access token |
| `CONFIG_GIT_DEFAULT_LABEL` | `dev` | No | Git branch/tag to use |

### Application Config (`config-server/src/main/resources/application.yml`)

```yaml
server:
  port: 8888

spring:
  application:
    name: config-server
  cloud:
    config:
      server:
        git:
          uri: ${CONFIG_GIT_URI}
          username: ${CONFIG_GIT_USERNAME:}
          password: ${CONFIG_GIT_TOKEN:}
          default-label: ${CONFIG_GIT_DEFAULT_LABEL:dev}
          clone-on-start: false
          force-pull: true
```

---

## Service Bootstrap Configuration

Every microservice (except Config Server itself) uses this minimal bootstrap pattern:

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

- `fail-fast: true` — service refuses to start if Config Server is unreachable
- `CONFIG_SERVER_URL` — override via env var in Docker/production

---

## Shared Application Config (`application.yml`)

Defaults shared across all services (from config repo):

```yaml
spring:
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:ehospital}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: 5
  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false

eureka:
  client:
    service-url:
      defaultZone: ${EUREKA_SERVER_URL:http://localhost:8761/eureka}
  instance:
    prefer-ip-address: true

management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus,metrics
  tracing:
    sampling:
      probability: 1.0
```

---

## Service-Specific Config

### API Gateway (`api-gateway.yml`)

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: auth-service
          uri: lb://auth-service
          predicates:
            - Path=/api/v1/auth/**
          filters:
            - name: CircuitBreaker
              args:
                name: authCircuitBreaker
                fallbackUri: forward:/fallback

        - id: user-service
          uri: lb://user-service
          predicates:
            - Path=/api/v1/users/**
          filters:
            - name: Retry
              args:
                retries: 3
                statuses: BAD_GATEWAY
            - name: CircuitBreaker
              args:
                name: userCircuitBreaker
                fallbackUri: forward:/fallback

        - id: notification-service
          uri: lb://notification-service
          predicates:
            - Path=/api/v1/notifications/**
          filters:
            - name: Retry
              args:
                retries: 3
            - name: CircuitBreaker
              args:
                name: notificationCircuitBreaker
                fallbackUri: forward:/fallback
```

### Auth Service (`auth-service.yml`)

```yaml
spring:
  security:
    # Public endpoints
    public-paths:
      - /api/v1/auth/**
      - /actuator/**
      - /v3/api-docs/**
      - /swagger-ui/**
```

### Notification Service (`notification-service.yml`)

```yaml
spring:
  mail:
    host: ${MAIL_HOST:smtp.gmail.com}
    port: ${MAIL_PORT:587}
    username: ${MAIL_USERNAME}
    password: ${MAIL_PASSWORD}
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true

  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USERNAME:guest}
    password: ${RABBITMQ_PASSWORD:guest}
```

---

## Environment Variables Reference

### Global (all services)

| Variable | Default | Description |
|----------|---------|-------------|
| `CONFIG_SERVER_URL` | `http://localhost:8888` | Config Server base URL |
| `EUREKA_SERVER_URL` | `http://localhost:8761/eureka` | Eureka server URL |
| `DB_HOST` | `localhost` | PostgreSQL host |
| `DB_PORT` | `5432` | PostgreSQL port |
| `DB_NAME` | `ehospital` | Database name |
| `DB_USERNAME` | — | Database user |
| `DB_PASSWORD` | — | Database password |

### Config Server Specific

| Variable | Default | Description |
|----------|---------|-------------|
| `CONFIG_GIT_URI` | GitHub URL | Git config repository |
| `CONFIG_GIT_USERNAME` | — | Git credentials |
| `CONFIG_GIT_TOKEN` | — | Git PAT |
| `CONFIG_GIT_DEFAULT_LABEL` | `dev` | Git branch |

### Notification Service Specific

| Variable | Default | Description |
|----------|---------|-------------|
| `MAIL_HOST` | `smtp.gmail.com` | SMTP host |
| `MAIL_PORT` | `587` | SMTP port |
| `MAIL_USERNAME` | — | Sender email |
| `MAIL_PASSWORD` | — | SMTP password |
| `RABBITMQ_HOST` | `localhost` | RabbitMQ host |
| `RABBITMQ_PORT` | `5672` | RabbitMQ port |
| `RABBITMQ_USERNAME` | `guest` | RabbitMQ user |
| `RABBITMQ_PASSWORD` | `guest` | RabbitMQ password |

---

## Config Repo Sample Structure

The `/e-hospital-config-repo-sample/` directory in this project contains ready-to-use template config files:

```
e-hospital-config-repo-sample/
├── application.yml                   # Shared defaults
├── application-docker.yml            # Docker profile overrides
├── application-dev.yml               # Dev profile overrides
├── api-gateway.yml
├── api-gateway-docker.yml
├── api-gateway-dev.yml
├── auth-service.yml
├── auth-service-docker.yml
├── auth-service-dev.yml
├── user-service.yml
├── user-service-dev.yml
├── notification-service.yml
├── config-server.yml
├── service-registry.yml
└── service-registry-dev.yml
```

Copy these files to your own Git repository and point `CONFIG_GIT_URI` at it.

---

## Active Profiles

| Profile | When Used | How to Activate |
|---------|-----------|----------------|
| (default) | Local development with local DB | No extra flag |
| `dev` | Local dev with overrides | `--spring.profiles.active=dev` |
| `docker` | Running inside Docker Compose | Set via `SPRING_PROFILES_ACTIVE=docker` env var |

---

[Back to Index](./index.md)
