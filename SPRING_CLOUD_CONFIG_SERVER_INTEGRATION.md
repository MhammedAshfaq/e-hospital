# Spring Cloud Config Server Integration Guide

This document explains how to integrate a centralized Spring Cloud Config Server into your current E-Hospital microservices setup.

It is written for your existing stack:

- Spring Boot `4.0.3`
- Spring Cloud `2025.1.1`
- Services: `service-registry`, `api-gateway`, `auth-service`, `user-service`, `notification-service`
- Local + Docker run modes

---

## 1) Why Add Config Server

Without Config Server, each service keeps all configuration in its own `application.yml`.

With Config Server:

- all shared config is managed in one place
- environment configs (`local`, `docker`, `prod`) are easier to manage
- secret rotation and config changes become cleaner
- services can refresh config without rebuild/redeploy (when refresh is enabled)

---

## 2) Target Architecture

```text
Config Git Repository (external or local)
        |
        v
spring-cloud-config-server (new service, e.g. port 8888)
        |
        +--> api-gateway
        +--> auth-service
        +--> user-service
        +--> notification-service
        +--> service-registry (optional but recommended)
```

Your services still register in Eureka and route through Gateway exactly as before.  
Config Server only centralizes property loading.

---

## 3) New Module To Add

Create a new module:

- `config-server`

Add it to parent modules in `pom.xml`.

### 3.1 Dependency (Config Server app)

Use this main dependency in `config-server/pom.xml`:

```xml
<dependency>
  <groupId>org.springframework.cloud</groupId>
  <artifactId>spring-cloud-config-server</artifactId>
</dependency>
```

Optional but useful:

- `spring-boot-starter-actuator`
- `spring-cloud-starter-netflix-eureka-client` (if you want Config Server discoverable)

### 3.2 Main Class

Enable config server:

```java
@SpringBootApplication
@EnableConfigServer
public class ConfigServerApplication { ... }
```

---

## 4) Config Server Application YAML

Example `config-server/src/main/resources/application.yml`:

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
          uri: ${CONFIG_GIT_URI:https://github.com/your-org/ehospital-config-repo.git}
          default-label: main
          clone-on-start: true
          # username/password or token can be passed as env vars when needed

eureka:
  client:
    service-url:
      defaultZone: ${EUREKA_CLIENT_SERVICEURL_DEFAULTZONE:http://localhost:8761/eureka/}
  instance:
    prefer-ip-address: true

management:
  endpoints:
    web:
      exposure:
        include: health,info
```

---

## 5) Config Repository Structure

In your separate config repo, create files by service name:

```text
ehospital-config-repo/
  application.yml
  application-docker.yml
  auth-service.yml
  auth-service-docker.yml
  user-service.yml
  user-service-docker.yml
  notification-service.yml
  notification-service-docker.yml
  api-gateway.yml
  api-gateway-docker.yml
  service-registry.yml
  service-registry-docker.yml
```

Rules:

- `application*.yml` -> common/shared defaults
- `<service-name>*.yml` -> service-specific overrides

---

## 6) Client-Side Integration (All Existing Services)

For each service (`api-gateway`, `auth-service`, `user-service`, `notification-service`, optionally `service-registry`), add Config Client dependency:

```xml
<dependency>
  <groupId>org.springframework.cloud</groupId>
  <artifactId>spring-cloud-starter-config</artifactId>
</dependency>
```

Then add this to local `application.yml`:

```yaml
spring:
  config:
    import: optional:configserver:${CONFIG_SERVER_URL:http://localhost:8888}
```

Important:

- `spring.application.name` must be set correctly (already true in your project)
- that name determines which file is fetched from config repo

---

## 7) Docker Integration

Add a new `config-server` service in `docker/docker-compose.yml` and expose port `8888`.

Recommended startup order for app services:

1. `postgres` / `rabbitmq`
2. `service-registry`
3. `config-server`
4. `auth-service`, `user-service`, `notification-service`
5. `api-gateway`

In Docker environment for each client service:

```yaml
environment:
  CONFIG_SERVER_URL: http://config-server:8888
```

If using private Git config repo:

- pass `CONFIG_GIT_URI`
- pass credentials/token as env vars or Docker secrets

---

## 8) Request/Resolution Flow

Example: `auth-service` starts in Docker.

1. `auth-service` reads `spring.config.import`
2. It calls `http://config-server:8888/auth-service/docker`
3. Config Server pulls/serves values from config repo
4. `auth-service` starts with merged properties
5. It registers to Eureka and serves traffic as usual

If Config Server is down and import is `optional`, service can still start with local fallback values.

---

## 9) Verification Checklist

After integration:

1. Open Config Server health:
   - `http://localhost:8888/actuator/health`
2. Test property endpoint:
   - `http://localhost:8888/auth-service/default`
   - `http://localhost:8888/api-gateway/docker`
3. Start services and check logs for:
   - `Located environment: name=auth-service, profiles=[docker]`
4. Validate app behavior using updated property from config repo.

---

## 10) Recommended Best Practices

- Keep secrets out of plain Git files (use Vault/secret manager or encrypted values)
- Keep shared defaults in `application.yml` only
- Keep service-specific values in `<service-name>.yml`
- Use `docker` profile files for container hostnames (`postgres`, `rabbitmq`, `jaeger`, etc.)
- Keep local fallback values in each service `application.yml` for resilience
- Add Config Server to observability (health + metrics)

---

## 11) Optional: Runtime Refresh

If you need runtime config refresh:

- expose `/actuator/refresh` on target services
- call refresh endpoint after config changes

For multi-service broadcast refresh, Spring Cloud Bus can be added later.

---

## 12) Minimal Migration Plan For Your Project

1. Create `config-server` module.
2. Add `spring-cloud-config-server` and `@EnableConfigServer`.
3. Create external config repo with your current YAMLs.
4. Add `spring-cloud-starter-config` to each existing service.
5. Add `spring.config.import` with local + Docker URL support.
6. Add `config-server` container in `docker/docker-compose.yml`.
7. Test local first, then Docker.

This gives you centralized, production-grade configuration without changing your core business flow.
