# Service Discovery Integration Guide (Eureka + API Gateway + Swagger)

This document explains, in simple terms, how service discovery is integrated in this project, how Gateway routes requests to each service, and how Swagger in Gateway points to the correct service docs.

---

## 1) What Is Integrated Here

Your project uses:

- `service-registry` as Eureka Server (service phonebook)
- `auth-service`, `user-service`, `notification-service` as Eureka clients
- `api-gateway` as Eureka client + request router
- SpringDoc Swagger UI in Gateway to aggregate all service APIs

Think of Eureka as a dynamic address book:

- service name -> current IP/port
- example: `auth-service` -> `192.168.x.x:8081` (or Docker container IP/port)

---

## 2) Where It Is Configured

### 2.1 Eureka Server

File: `service-registry/src/main/resources/application.yml`

```yaml
server:
  port: 8761

spring:
  application:
    name: service-registry

eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
```

Meaning:

- Runs Eureka dashboard on `http://localhost:8761`
- Does not register itself as a client

### 2.2 Each Microservice Registers Itself

Files:

- `auth-service/src/main/resources/application.yml`
- `user-service/src/main/resources/application.yml`
- `notification-service/src/main/resources/application.yml`

Common block:

```yaml
spring:
  application:
    name: auth-service # user-service / notification-service

eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true
```

Meaning:

- On startup, service registers with Eureka using `spring.application.name`
- `prefer-ip-address: true` registers IP-based instance info (useful in Docker/K8s too)

### 2.3 API Gateway Uses Service Names (Not Fixed Ports)

File: `api-gateway/src/main/resources/application.yml`

```yaml
spring:
  cloud:
    gateway:
      discovery:
        locator:
          enabled: true
          lower-case-service-id: true
```

And explicit route mapping:

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: auth-service
          uri: lb://auth-service
          predicates:
            - Path=/api/v1/auth/**
```

Meaning:

- `lb://auth-service` = ask Eureka for available `auth-service` instances
- Gateway forwards request to resolved instance (load-balanced)

---

## 3) N-to-N Flow (Many-to-Many)

In production, you can have many clients and many service instances.

Example:

- N clients: Web app, Mobile app, Admin app, partner systems
- M gateway instances (for scale)
- Multiple service instances per microservice

```text
N Clients
   |
   v
M API Gateway Instances
   |
   +--> Eureka Registry (service lookup)
   |
   +--> auth-service instances (A1, A2, A3)
   +--> user-service instances (U1, U2)
   +--> notification-service instances (N1, N2, N3, N4)
```

So this is N-to-N in runtime:

- many incoming clients -> many service instances
- routing is dynamic through Eureka + `lb://service-name`

---

## 4) Exact Flow: Client Register API -> Auth Service

Client calls:

```http
POST http://localhost:8080/api/v1/auth/register
```

Step-by-step:

1. Request enters `api-gateway` (port 8080)
2. Gateway matches route predicate: `Path=/api/v1/auth/**`
3. Gateway sees target URI: `lb://auth-service`
4. Gateway asks Eureka: "Give me healthy instances for `auth-service`"
5. Eureka returns instance(s), e.g. `10.0.0.14:8081`
6. Gateway forwards the same POST request to selected auth instance
7. Auth service processes request and sends response
8. Gateway returns response to client

Important:

- Client does not need to know `8081`
- Only Gateway URL is needed (`8080`)

---

## 5) How Gateway Swagger Finds Auth Docs Correctly

In Gateway:

```yaml
springdoc:
  swagger-ui:
    path: /swagger-ui.html
    urls:
      - name: Auth Service
        url: /auth-service/v3/api-docs
```

This tells Swagger UI: fetch docs from Gateway path `/auth-service/v3/api-docs`.

Gateway docs route:

```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: auth-service-docs
          uri: lb://auth-service
          predicates:
            - Path=/auth-service/v3/api-docs/**
          filters:
            - StripPrefix=1
```

Docs flow:

1. Browser opens `http://localhost:8080/swagger-ui.html`
2. Swagger UI requests `/auth-service/v3/api-docs`
3. Gateway matches `auth-service-docs` route
4. `StripPrefix=1` changes path to `/v3/api-docs`
5. Gateway resolves `lb://auth-service` via Eureka
6. Gateway calls selected auth instance `/v3/api-docs`
7. OpenAPI JSON returns to Swagger UI
8. Auth APIs show in dropdown

Why this goes to the correct host/port:

- Because `lb://auth-service` is resolved by Eureka at runtime
- No hardcoded `localhost:8081` required in Gateway Swagger settings

---

## 6) Why API Calls from Gateway Swagger Stay on Gateway Host

In auth service OpenAPI config:

File: `auth-service/src/main/java/com/ehospital/config/OpenApiConfig.java`

```java
new OpenAPI().servers(List.of(
    new Server().url("/").description("Gateway / Current Host")
));
```

Meaning:

- Server URL is relative (`/`)
- When Swagger UI is opened on Gateway, "Try it out" uses Gateway host (`localhost:8080`)
- This avoids direct browser calls to service ports and reduces CORS issues

---

## 7) Quick Verification Checklist

1. Start order:
   - `service-registry`
   - `auth-service`, `user-service`, `notification-service`
   - `api-gateway`
2. Open Eureka dashboard:
   - `http://localhost:8761`
   - Verify all services are `UP`
3. Test auth API through Gateway:
   - `POST http://localhost:8080/api/v1/auth/register`
4. Test aggregated Swagger:
   - `http://localhost:8080/swagger-ui.html`
   - Select "Auth Service" from dropdown
5. Test direct service Swagger (optional):
   - `http://localhost:8081/swagger-ui/index.html`

---

## 8) Summary (Simple One-Liner)

Gateway routes by service name (`lb://auth-service`), Eureka resolves the current auth instance IP/port, and Swagger UI uses Gateway paths that are forwarded through those same discovery-based routes.
