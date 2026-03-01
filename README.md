# E-Hospital Management System

A **SaaS-based, multi-tenant hospital management system** built with **Spring Boot 4.0.3**, **Java 21**, and **Spring Cloud 2025.1.1 (Oakwood)**. This parent project serves as the foundation for a distributed microservices architecture that supports multiple hospitals (tenants), each with multiple branches and departments.

---

## Table of Contents

- [Overview](#overview)
- [System Architecture](#system-architecture)
- [Multi-Tenant Hierarchy](#multi-tenant-hierarchy)
- [User Roles & Access Control](#user-roles--access-control)
- [Implemented Services](#implemented-services)
  - [Service Registry](#1-service-registry--service-registry)
  - [API Gateway](#2-api-gateway--api-gateway)
  - [Auth Service](#3-auth-service--auth-service)
  - [User Service](#4-user-service--user-service)
  - [Notification Service](#5-notification-service--notification-service)
- [Planned Services](#planned-services)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Database](#database)
- [Service Discovery (Eureka)](#service-discovery-eureka)
- [API Documentation (Swagger)](#api-documentation-swagger)
- [Prerequisites](#prerequisites)
- [Getting Started](#getting-started)
- [Docker](#docker)
- [Configuration](#configuration)
- [Contributing](#contributing)

---

## Overview

| Property            | Value                                   |
|---------------------|-----------------------------------------|
| Group ID            | `com.ehospital`                         |
| Artifact ID         | `e-hospital`                            |
| Version             | `0.0.1-SNAPSHOT`                        |
| Packaging           | POM (multi-module parent)               |
| Java                | 21 (LTS)                                |
| Spring Boot         | 4.0.3                                   |
| Spring Cloud        | 2025.1.1 (Oakwood)                      |
| Spring Framework    | 7.0.5                                   |
| Build Tool          | Apache Maven 3.9.12                     |
| Database            | PostgreSQL (single shared DB: `ehospital`) |
| Migrations          | Flyway (custom naming: `service_timestamp__description.sql`) |
| Service Discovery   | Netflix Eureka                          |
| API Gateway         | Spring Cloud Gateway (WebFlux)          |
| API Docs            | SpringDoc OpenAPI 3.0.1 (Swagger UI)    |

---

## System Architecture

```
                              ┌──────────────────────┐
                              │   Client / Browser   │
                              └──────────┬───────────┘
                                         │
                              ┌──────────▼───────────┐
                              │   API Gateway        │
                              │   Port: 8080         │
                              │   Swagger UI         │
                              │   Load Balancing     │
                              └──────────┬───────────┘
                                         │
              ┌──────────────────────────┼──────────────────────────┐
              │                          │                          │
   ┌──────────▼──────────┐  ┌───────────▼──────────┐  ┌───────────▼───────────┐
   │   Auth Service      │  │   User Service       │  │  Notification Service │
   │   Port: 8081        │  │   Port: 8082         │  │  Port: 8083           │
   │   JWT, RBAC, Login  │  │   Profiles, Staff    │  │  Email, SMS, Push     │
   └──────────┬──────────┘  └───────────┬──────────┘  └───────────┬───────────┘
              │                          │                          │
              └──────────────────────────┼──────────────────────────┘
                                         │
                              ┌──────────▼───────────┐
                              │   PostgreSQL         │
                              │   Database: ehospital│
                              │   Port: 5432         │
                              └──────────────────────┘

                              ┌──────────────────────┐
                              │   Service Registry   │
                              │   (Eureka Server)    │
                              │   Port: 8761         │
                              │   Dashboard UI       │
                              └──────────────────────┘
```

---

## Multi-Tenant Hierarchy

```
SaaS Platform (E-Hospital)
│
├── Super Admin                         ← Manages the entire SaaS platform
│   └── Sub Admin(s)                    ← Assists Super Admin
│
├── Tenant A (Hospital Organization)    ← e.g., "City Healthcare Group"
│   ├── Tenant Admin                    ← Manages all branches of this tenant
│   │
│   ├── Branch 1 (Main Hospital)
│   │   ├── Branch Admin
│   │   ├── Departments
│   │   │   ├── Reception → Receptionist(s)
│   │   │   ├── General Medicine → Doctor(s)
│   │   │   ├── Pharmacy → Pharmacist(s)
│   │   │   ├── Radiology → Radiologist(s)
│   │   │   ├── Laboratory → Lab Technician(s)
│   │   │   └── ... (configurable)
│   │   └── Patients
│   │
│   ├── Branch 2 (Clinic Downtown)
│   │   └── ...
│   └── Branch N ...
│
├── Tenant B (Another Hospital Org)
│   └── ...
└── Tenant N ...
```

---

## User Roles & Access Control

### Role Hierarchy

```
Super Admin
  └── Sub Admin
        └── Tenant Admin
              └── Branch Admin
                    ├── Doctor
                    ├── Receptionist
                    ├── Pharmacist
                    ├── Radiologist
                    ├── Lab Technician
                    ├── Nurse
                    ├── Accountant
                    └── Patient
```

All 12 roles are seeded via Flyway migration on first startup.

---

## Implemented Services

### Service Port Map

| Service            | Module               | Port   | Status |
|--------------------|----------------------|--------|--------|
| Service Registry   | `service-registry`   | 8761   | ✅ Done |
| API Gateway        | `api-gateway`        | 8080   | ✅ Done |
| Auth Service       | `auth-service`       | 8081   | ✅ Done |
| User Service       | `user-service`       | 8082   | ✅ Done |
| Notification Service | `notification-service` | 8083 | ✅ Done |

---

### 1. Service Registry — `service-registry`

Netflix Eureka Server for service discovery and registration.

| Property            | Value                              |
|---------------------|------------------------------------|
| Port                | 8761                               |
| Dashboard           | http://localhost:8761              |
| Technology          | Spring Cloud Netflix Eureka Server  |
| Self-register       | Disabled                           |
| Self-preservation   | Disabled                           |

**Main Class:** `ServiceRegistryApplication.java`

```
@SpringBootApplication
@EnableEurekaServer
```

**Key Config (`application.yml`):**

```yaml
server:
  port: 8761
eureka:
  client:
    register-with-eureka: false
    fetch-registry: false
  dashboard:
    enabled: true
    path: /
```

**Dependencies:**

| Dependency | Purpose |
|---|---|
| `spring-cloud-starter-netflix-eureka-server` | Eureka Server |
| `spring-boot-starter-actuator` | Health checks |

---

### 2. API Gateway — `api-gateway`

Single entry point for all client requests. Routes to microservices via Eureka service discovery. Hosts the aggregated Swagger UI for all services.

| Property            | Value                              |
|---------------------|------------------------------------|
| Port                | 8080                               |
| Swagger UI          | http://localhost:8080/swagger-ui.html |
| Technology          | Spring Cloud Gateway (WebFlux)     |
| Service Discovery   | Eureka Client (auto-routing)       |

**Main Class:** `ApiGatewayApplication.java`

**Routing (via Eureka discovery locator):**

| Client URL (port 8080)          | Routed To          |
|---------------------------------|--------------------|
| `/api/v1/auth/**`               | `lb://auth-service` |
| `/api/v1/users/**`              | `lb://user-service` |
| `/api/v1/notifications/**`      | `lb://notification-service` |
| `/auth-service/v3/api-docs`     | Auth Service docs (auto-discovered) |
| `/user-service/v3/api-docs`     | User Service docs (auto-discovered) |
| `/notification-service/v3/api-docs` | Notification Service docs (auto-discovered) |

**Swagger Aggregation:** The gateway Swagger UI has a dropdown to switch between all service API docs.

**Dependencies:**

| Dependency | Purpose |
|---|---|
| `spring-cloud-starter-gateway-server-webflux` | Reactive API Gateway |
| `spring-cloud-starter-netflix-eureka-client` | Service discovery |
| `spring-boot-starter-actuator` | Health, gateway routes |
| `springdoc-openapi-starter-webflux-ui:3.0.1` | Swagger UI aggregation |

**Key Config Properties (Spring Cloud 2025.1):**

> In Spring Cloud 2025.1, gateway properties moved under `spring.cloud.gateway.server.webflux.*`

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          discovery:
            locator:
              enabled: true
              lower-case-service-id: true
          routes:
            - id: auth-service
              uri: lb://auth-service
              predicates:
                - Path=/api/v1/auth/**
```

---

### 3. Auth Service — `auth-service`

Handles user authentication, registration, and role-based access control.

| Property            | Value                              |
|---------------------|------------------------------------|
| Port                | 8081                               |
| Swagger UI          | http://localhost:8081/swagger-ui/index.html |
| API Docs JSON       | http://localhost:8081/v3/api-docs   |
| Base Path           | `/api/v1/auth`                     |
| Security            | Spring Security (Stateless, JWT-ready) |
| Password Hashing    | BCrypt                             |

**API Endpoints:**

| Method | URL | Description | Auth |
|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Register a new user | Public |
| `POST` | `/api/v1/auth/login` | Login with email/password | Public |

**Register Request Body:**

```json
{
  "email": "admin@hospital.com",
  "password": "securePassword123",
  "phone": "+91-9876543210",
  "tenantId": 1,
  "branchId": 1,
  "roleName": "SUPER_ADMIN"
}
```

**Login Request Body:**

```json
{
  "email": "admin@hospital.com",
  "password": "securePassword123"
}
```

**Response:**

```json
{
  "userId": 1,
  "email": "admin@hospital.com",
  "role": "SUPER_ADMIN",
  "message": "Login successful"
}
```

**Package Structure:**

```
com.ehospital/
├── AuthServiceApplication.java
├── api/
│   └── AuthController.java
├── service/
│   └── AuthService.java
├── domain/
│   ├── User.java
│   └── Role.java
├── repository/
│   ├── UserRepository.java
│   └── RoleRepository.java
├── dto/
│   ├── RegisterRequest.java
│   ├── LoginRequest.java
│   └── AuthResponse.java
└── config/
    ├── SecurityConfig.java
    ├── FlywayConfig.java
    ├── OpenApiConfig.java
    └── DatabaseInitializer.java
```

**Database Tables (created by Flyway):**

| Table | Purpose |
|---|---|
| `roles` | 12 predefined roles (SUPER_ADMIN, DOCTOR, PATIENT, etc.) |
| `permissions` | Fine-grained permission definitions |
| `role_permissions` | Many-to-many role-permission mapping |
| `users` | User accounts with email, password hash, role, tenant/branch |
| `refresh_tokens` | JWT refresh token storage |
| `password_reset_tokens` | Password reset flow |
| `auth_schema_history` | Flyway migration history for auth-service |

**Migration File:** `auth_20260222113224__table_set_up.sql`

**Dependencies:**

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-web` | REST API |
| `spring-boot-starter-security` | Authentication, BCrypt |
| `spring-boot-starter-data-jpa` | JPA/Hibernate ORM |
| `spring-boot-starter-validation` | Request validation |
| `spring-boot-starter-actuator` | Health checks |
| `spring-cloud-starter-netflix-eureka-client` | Service discovery |
| `springdoc-openapi-starter-webmvc-ui:3.0.1` | Swagger UI |
| `jjwt-api / jjwt-impl / jjwt-jackson:0.12.6` | JWT token library |
| `postgresql` | Database driver |
| `flyway-core` + `flyway-database-postgresql` | DB migrations |

**Security Config:** Public endpoints: `/api/v1/auth/**`, `/actuator/**`, `/v3/api-docs/**`, `/swagger-ui/**`. All others require authentication.

---

### 4. User Service — `user-service`

Manages user profiles and staff management. Currently set up with infrastructure (Flyway, Eureka, Swagger) — business endpoints to be added.

| Property            | Value                              |
|---------------------|------------------------------------|
| Port                | 8082                               |
| Swagger UI          | http://localhost:8082/swagger-ui/index.html |
| API Docs JSON       | http://localhost:8082/v3/api-docs   |
| Base Path           | `/api/v1/users`                    |

**Package Structure:**

```
com.ehospital/
├── UserServiceApplication.java
└── config/
    ├── FlywayConfig.java
    ├── OpenApiConfig.java
    └── DatabaseInitializer.java
```

**Dependencies:**

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-web` | REST API |
| `spring-boot-starter-data-jpa` | JPA/Hibernate ORM |
| `spring-boot-starter-validation` | Request validation |
| `spring-boot-starter-actuator` | Health checks |
| `spring-cloud-starter-netflix-eureka-client` | Service discovery |
| `springdoc-openapi-starter-webmvc-ui:3.0.1` | Swagger UI |
| `postgresql` | Database driver |
| `flyway-core` + `flyway-database-postgresql` | DB migrations |

**Flyway:** Migration prefix `user_`, history table `user_schema_history`

---

### 5. Notification Service — `notification-service`

Multi-channel notification hub for email, SMS, push, and in-app notifications. Currently set up with infrastructure — business endpoints to be added.

| Property            | Value                              |
|---------------------|------------------------------------|
| Port                | 8083                               |
| Swagger UI          | http://localhost:8083/swagger-ui/index.html |
| API Docs JSON       | http://localhost:8083/v3/api-docs   |
| Base Path           | `/api/v1/notifications`            |
| Mail                | Spring Mail (SMTP)                 |
| Message Broker      | RabbitMQ                           |

**Package Structure:**

```
com.ehospital/
├── NotificationServiceApplication.java
└── config/
    ├── FlywayConfig.java
    ├── OpenApiConfig.java
    └── DatabaseInitializer.java
```

**Dependencies:**

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-web` | REST API |
| `spring-boot-starter-mail` | Email via SMTP |
| `spring-boot-starter-amqp` | RabbitMQ integration |
| `spring-boot-starter-data-jpa` | JPA/Hibernate ORM |
| `spring-boot-starter-validation` | Request validation |
| `spring-boot-starter-actuator` | Health checks |
| `spring-cloud-starter-netflix-eureka-client` | Service discovery |
| `springdoc-openapi-starter-webmvc-ui:3.0.1` | Swagger UI |
| `postgresql` | Database driver |
| `flyway-core` + `flyway-database-postgresql` | DB migrations |

**Flyway:** Migration prefix `notification_`, history table `notification_schema_history`

**External Config (via environment variables):**

| Variable | Default | Purpose |
|---|---|---|
| `MAIL_HOST` | `smtp.gmail.com` | SMTP server |
| `MAIL_PORT` | `587` | SMTP port |
| `MAIL_USERNAME` | — | Email account |
| `MAIL_PASSWORD` | — | Email password / app password |
| `RABBITMQ_HOST` | `localhost` | RabbitMQ host |
| `RABBITMQ_PORT` | `5672` | RabbitMQ port |

---

## Planned Services

| # | Service | Module | Priority |
|---|---|---|---|
| 6 | Config Service | `config-service` | Critical |
| 7 | Tenant Service | `tenant-service` | Critical |
| 8 | Branch Service | `branch-service` | Critical |
| 9 | Department Service | `department-service` | Medium |
| 10 | Patient Service | `patient-service` | High |
| 11 | Doctor Service | `doctor-service` | High |
| 12 | Appointment Service | `appointment-service` | High |
| 13 | OPD Service | `opd-service` | High |
| 14 | IPD Service | `ipd-service` | High |
| 15 | EMR Service | `emr-service` | High |
| 16 | Pharmacy Service | `pharmacy-service` | Medium |
| 17 | Laboratory Service | `laboratory-service` | Medium |
| 18 | Radiology Service | `radiology-service` | Medium |
| 19 | Billing Service | `billing-service` | Medium |
| 20 | Payment Service | `payment-service` | Medium |
| 21 | Subscription Service | `subscription-service` | Medium |
| 22 | Report Service | `report-service` | Low |
| 23 | File Service | `file-service` | Low |
| 24 | Audit Service | `audit-service` | Low |

---

## Tech Stack

| Technology | Version | Purpose |
|---|---|---|
| Java | 21 (LTS) | Programming language |
| Spring Boot | 4.0.3 | Application framework |
| Spring Framework | 7.0.5 | Core framework |
| Spring Cloud | 2025.1.1 (Oakwood) | Microservices infrastructure |
| Spring Cloud Gateway | 5.0.x (WebFlux) | API Gateway |
| Spring Cloud Netflix Eureka | 5.0.x | Service discovery |
| Spring Security | — | Authentication & authorization |
| Spring Data JPA | — | Database access (ORM) |
| Flyway | — | Database migrations |
| SpringDoc OpenAPI | 3.0.1 | Swagger UI / API documentation |
| PostgreSQL | 16+ | Relational database |
| RabbitMQ | 3.12+ | Asynchronous messaging |
| HikariCP | — | Connection pooling (5 per service) |
| Lombok | — | Boilerplate reduction |
| Apache Maven | 3.9.12 | Build & dependency management |
| Docker | — | Containerization |

---

## Project Structure

```
e-hospital/                              ← Parent POM
├── pom.xml                              ← Parent build config (Spring Boot 4.0.3, Cloud 2025.1.1)
├── README.md                            ← This documentation
├── docker-compose.yml                   ← Docker orchestration
├── create-migration.sh                  ← Flyway migration file generator
├── .dockerignore
│
├── service-registry/            ✅       ← Eureka Server (port 8761)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/ehospital/
│       │   └── ServiceRegistryApplication.java
│       └── resources/
│           ├── application.yml
│           └── application-docker.yml
│
├── api-gateway/                 ✅       ← Spring Cloud Gateway (port 8080)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/ehospital/
│       │   └── ApiGatewayApplication.java
│       └── resources/
│           ├── application.yml
│           └── application-docker.yml
│
├── auth-service/                ✅       ← Auth & RBAC (port 8081)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/ehospital/
│       │   ├── AuthServiceApplication.java
│       │   ├── api/AuthController.java
│       │   ├── service/AuthService.java
│       │   ├── domain/{User,Role}.java
│       │   ├── repository/{UserRepository,RoleRepository}.java
│       │   ├── dto/{RegisterRequest,LoginRequest,AuthResponse}.java
│       │   └── config/{SecurityConfig,FlywayConfig,OpenApiConfig,DatabaseInitializer}.java
│       └── resources/
│           ├── application.yml
│           ├── application-docker.yml
│           └── db/migration/auth_20260222113224__table_set_up.sql
│
├── user-service/                ✅       ← User Profiles (port 8082)
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/ehospital/
│       │   ├── UserServiceApplication.java
│       │   └── config/{FlywayConfig,OpenApiConfig,DatabaseInitializer}.java
│       └── resources/
│           ├── application.yml
│           ├── application-docker.yml
│           └── db/migration/
│
└── notification-service/        ✅       ← Notifications (port 8083)
    ├── pom.xml
    ├── Dockerfile
    └── src/main/
        ├── java/com/ehospital/
        │   ├── NotificationServiceApplication.java
        │   └── config/{FlywayConfig,OpenApiConfig,DatabaseInitializer}.java
        └── resources/
            ├── application.yml
            ├── application-docker.yml
            └── db/migration/
```

---

## Database

### Shared Database Architecture

All services share a single PostgreSQL database (`ehospital`) using the `public` schema. Each service has its own Flyway migration history table.

| Service | Migration Prefix | History Table | Migration Example |
|---|---|---|---|
| auth-service | `auth_` | `auth_schema_history` | `auth_20260222113224__table_set_up.sql` |
| user-service | `user_` | `user_schema_history` | `user_20260221100000__init_users_schema.sql` |
| notification-service | `notification_` | `notification_schema_history` | `notification_20260222125716__notification_table.sql` |

### Auto Database Creation

Each service calls `DatabaseInitializer.createDatabaseIfNotExists()` in its `main()` method before Spring starts. This connects to the default `postgres` database and creates `ehospital` if it doesn't exist.

### Connection Pooling (HikariCP)

Each service maintains its own connection pool:

| Setting | Value | Description |
|---|---|---|
| `maximum-pool-size` | 5 | Max concurrent DB connections |
| `minimum-idle` | 2 | Minimum idle connections |
| `idle-timeout` | 30000ms | Close idle connections after 30s |
| `connection-timeout` | 20000ms | Max wait for a connection |
| `max-lifetime` | 1800000ms | Recycle connections every 30min |

Total connections to PostgreSQL: **5 x 3 = 15 max**

### Creating New Migrations

```bash
./create-migration.sh <service-name> <description>
# Example:
./create-migration.sh auth add_oauth_providers
# Creates: auth-service/src/main/resources/db/migration/auth_20260223150000__add_oauth_providers.sql
```

---

## Service Discovery (Eureka)

### How It Works

1. **Service Registry** starts on port 8761
2. Each microservice registers itself with Eureka on startup (auto-configured via classpath)
3. API Gateway queries Eureka to find service instances by name (`lb://auth-service`)
4. If a service goes down, Eureka removes it after the heartbeat timeout

### Configuration in Each Service

**Dependency** (pom.xml):
```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
</dependency>
```

**Config** (application.yml):
```yaml
eureka:
  client:
    service-url:
      defaultZone: http://localhost:8761/eureka/
  instance:
    prefer-ip-address: true
```

No `@EnableEurekaClient` annotation needed — auto-configured by Spring Boot.

### API Gateway Mapping Explained (Simple Terms)

In this project, Eureka is like a **phonebook**.  
Each service writes its name + address into Eureka:

- `auth-service` -> `http://<host>:8081`
- `user-service` -> `http://<host>:8082`
- `notification-service` -> `http://<host>:8083`

The gateway never hardcodes `localhost:8081` for business APIs.  
Instead, it uses service names with load-balancer URIs:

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
- Client calls Gateway URL: `http://localhost:8080/api/v1/auth/register`
- Gateway checks route match (`/api/v1/auth/**`)
- Gateway asks Eureka: "Where is `auth-service` running now?"
- Eureka returns instance details (IP/port)
- Gateway forwards the request to that service instance

So if auth-service IP/port changes, routing still works because lookup is by **service name**, not fixed URL.

### Dashboard

Open **http://localhost:8761** to see all registered services, their status, IPs, and ports.

---

## API Documentation (Swagger)

### Access URLs

| URL | What It Shows |
|---|---|
| http://localhost:8080/swagger-ui.html | All services combined (via Gateway) |
| http://localhost:8081/swagger-ui/index.html | Auth Service only |
| http://localhost:8082/swagger-ui/index.html | User Service only |
| http://localhost:8083/swagger-ui/index.html | Notification Service only |

The gateway Swagger UI aggregates all service docs with a dropdown selector to switch between them.

### How Gateway Swagger Knows Service API-Docs URLs

In `api-gateway` config:

```yaml
springdoc:
  swagger-ui:
    urls:
      - name: Auth Service
        url: /auth-service/v3/api-docs
      - name: User Service
        url: /user-service/v3/api-docs
      - name: Notification Service
        url: /notification-service/v3/api-docs
```

These are not direct service host URLs. They are **gateway paths**.

Gateway has matching docs routes:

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

Example flow for Auth docs:
- Browser opens Gateway Swagger UI (`http://localhost:8080/swagger-ui.html`)
- Swagger UI requests `/auth-service/v3/api-docs`
- Gateway route `auth-service-docs` matches
- `StripPrefix=1` converts path to `/v3/api-docs`
- Gateway forwards to `lb://auth-service` + `/v3/api-docs`
- Auth service returns OpenAPI JSON
- Swagger UI renders Auth APIs in dropdown

This is why gateway Swagger can show all services in one place.

### Technology

| Library | Version | Used By |
|---|---|---|
| `springdoc-openapi-starter-webmvc-ui` | 3.0.1 | auth, user, notification services |
| `springdoc-openapi-starter-webflux-ui` | 3.0.1 | api-gateway |

> Version 3.0.1 is required for Spring Boot 4.x / Spring Framework 7.x compatibility.

---

## Prerequisites

- **Java 21+** — [Download](https://adoptium.net/)
- **Maven 3.9+** *(or use the included Maven Wrapper)*
- **PostgreSQL 16+** — [Download](https://www.postgresql.org/download/)
- **RabbitMQ 3.12+** — For notification-service
- **Docker** *(optional)* — [Download](https://www.docker.com/products/docker-desktop/)

---

## Getting Started

### 1. Clone & Build

```bash
git clone <repository-url>
cd e-hospital
./mvnw clean install -DskipTests
```

### 2. Start Services (in order)

```bash
# Terminal 1 — Eureka Server (must start first)
./mvnw clean spring-boot:run -pl service-registry

# Terminal 2 — Auth Service
./mvnw clean spring-boot:run -pl auth-service

# Terminal 3 — User Service
./mvnw clean spring-boot:run -pl user-service

# Terminal 4 — Notification Service
./mvnw clean spring-boot:run -pl notification-service

# Terminal 5 — API Gateway (start last)
./mvnw clean spring-boot:run -pl api-gateway
```

### 3. Verify

| Check | URL |
|---|---|
| Eureka Dashboard | http://localhost:8761 |
| Gateway Swagger UI | http://localhost:8080/swagger-ui.html |
| Auth Service Health | http://localhost:8081/actuator/health |
| Register Admin | `POST http://localhost:8080/api/v1/auth/register` |

### 4. Test Auth API

```bash
# Register an admin user (through gateway)
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@test.com","password":"123456","roleName":"SUPER_ADMIN"}'

# Login (through gateway)
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@test.com","password":"123456"}'
```

---

## Docker

### Build & Run All Services

```bash
# Step 1 — Build all JARs
./mvnw clean package -DskipTests

# Step 2 — Build and start all containers
docker compose up --build -d

# Step 3 — Check status
docker compose ps

# Step 4 — View logs
docker compose logs -f auth-service

# Stop everything
docker compose down
```

### Docker Services

| Container | Image | Port |
|---|---|---|
| `ehospital-postgres` | `postgres:16-alpine` | 5432 |
| `ehospital-rabbitmq` | `rabbitmq:3-management-alpine` | 5672, 15672 |
| `ehospital-service-registry` | Built from `service-registry/` | 8761 |
| `ehospital-api-gateway` | Built from `api-gateway/` | 8080 |
| `ehospital-auth-service` | Built from `auth-service/` | 8081 |
| `ehospital-user-service` | Built from `user-service/` | 8082 |
| `ehospital-notification-service` | Built from `notification-service/` | 8083 |

### Docker vs Local

Each service has two config files:
- `application.yml` — default (localhost)
- `application-docker.yml` — Docker overrides (container names instead of localhost)

In Docker, `SPRING_PROFILES_ACTIVE=docker` activates the Docker profile, which changes:

| Config | Local | Docker |
|---|---|---|
| PostgreSQL | `localhost:5432` | `postgres:5432` |
| Eureka Server | `localhost:8761` | `service-registry:8761` |
| RabbitMQ | `localhost:5672` | `rabbitmq:5672` |

`prefer-ip-address: true` ensures services register their container IP with Eureka, making inter-container routing work correctly.

---

## Configuration

### Environment Variables

| Variable | Default | Used By | Purpose |
|---|---|---|---|
| `DB_HOST` | `localhost` | auth, user, notification | PostgreSQL host |
| `DB_USERNAME` | `postgres` | auth, user, notification | DB username |
| `DB_PASSWORD` | `postgres` | auth, user, notification | DB password |
| `JWT_SECRET` | `your-256-bit-secret...` | auth | JWT signing key |
| `MAIL_HOST` | `smtp.gmail.com` | notification | SMTP server |
| `MAIL_USERNAME` | — | notification | Email account |
| `MAIL_PASSWORD` | — | notification | Email app password |
| `RABBITMQ_HOST` | `localhost` | notification | Message broker |

### Build Commands

| Command | Description |
|---|---|
| `./mvnw clean install` | Build all modules |
| `./mvnw clean install -pl <module>` | Build specific module |
| `./mvnw clean spring-boot:run -pl <module>` | Run specific service |
| `./mvnw test -pl <module>` | Run tests for module |
| `./mvnw clean package -DskipTests` | Package JARs (for Docker) |

---

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/your-feature`)
3. Commit your changes (`git commit -m "Add your feature"`)
4. Push to the branch (`git push origin feature/your-feature`)
5. Open a Pull Request

### Branch Naming

```
feature/   → New features         (feature/patient-registration)
bugfix/    → Bug fixes            (bugfix/appointment-overlap)
hotfix/    → Critical fixes       (hotfix/auth-token-expiry)
```

---

## Reference Documentation

- [Spring Boot 4.0.3](https://docs.spring.io/spring-boot/4.0.3/)
- [Spring Cloud 2025.1](https://spring.io/projects/spring-cloud)
- [Spring Cloud Gateway](https://docs.spring.io/spring-cloud-gateway/reference/)
- [Spring Security](https://docs.spring.io/spring-security/reference/)
- [Spring Data JPA](https://docs.spring.io/spring-data/jpa/reference/)
- [SpringDoc OpenAPI 3.0](https://springdoc.org/)
- [Flyway](https://documentation.red-gate.com/flyway)
- [Netflix Eureka](https://cloud.spring.io/spring-cloud-netflix/reference/html/)

---

> **E-Hospital Management System** — A SaaS platform digitizing healthcare, one tenant at a time.
