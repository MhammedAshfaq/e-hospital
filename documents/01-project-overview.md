# Project Overview

## What is E-Hospital?

E-Hospital is a **SaaS-based Hospital Management System** designed to serve multiple hospital organizations (tenants) from a single platform. Each tenant can have multiple branches, and each branch contains departments staffed by doctors, nurses, receptionists, and other roles.

The platform is built as a **collection of independent microservices** that communicate through an API Gateway, register themselves with a service discovery server, and receive their configuration from a centralized config server.

---

## Goals

- Provide a complete, cloud-native hospital management platform
- Support **multi-tenancy** — one SaaS platform, many hospital clients
- Enable **role-based access control** across 12 distinct hospital staff roles
- Be horizontally scalable — each service scales independently
- Be observable — full tracing, metrics, and log aggregation out of the box

---

## Tech Stack

### Core

| Layer | Technology | Version |
|-------|-----------|---------|
| Language | Java | 21 (LTS) |
| Framework | Spring Boot | 4.0.3 |
| Cloud | Spring Cloud | 2025.1.1 (Oakwood) |
| Build | Apache Maven | 3.9.12 |

### Data

| Component | Technology |
|-----------|-----------|
| Database | PostgreSQL 16+ |
| ORM | Spring Data JPA + Hibernate |
| Migrations | Flyway |
| Connection Pool | HikariCP (5 max per service) |

### Infrastructure

| Component | Technology | Port |
|-----------|-----------|------|
| Service Discovery | Netflix Eureka | 8761 |
| API Gateway | Spring Cloud Gateway (WebFlux) | 8080 |
| Config Server | Spring Cloud Config | 8888 |
| Message Broker | RabbitMQ 3.13 | 5672 / 15672 |

### Security

| Component | Technology |
|-----------|-----------|
| Auth Framework | Spring Security |
| Password Hashing | BCrypt |
| Token Library | JJWT 0.12.6 |
| Session Strategy | Stateless (JWT-ready) |

### Observability

| Tool | Purpose | Port |
|------|---------|------|
| Jaeger | Distributed tracing (OpenTelemetry) | 16686 |
| Prometheus | Metrics collection | 9090 |
| Grafana | Dashboards | 3000 |
| Loki | Log aggregation | 3100 |
| Alertmanager | Alert routing | 9093 |

### API Documentation

| Tool | Technology |
|------|-----------|
| API Docs | SpringDoc OpenAPI 3.0.1 |
| UI | Swagger UI (aggregated at Gateway) |

---

## Module Summary

| Module | Port | Status | Purpose |
|--------|------|--------|---------|
| `config-server` | 8888 | Complete | Centralized external configuration |
| `service-registry` | 8761 | Complete | Eureka service discovery |
| `api-gateway` | 8080 | Complete | Single entry point, routing, circuit breaker |
| `auth-service` | 8081 | Complete | Registration, login, RBAC |
| `user-service` | 8082 | Scaffold | User profiles, staff management |
| `notification-service` | 8083 | Scaffold | Email, SMS, push notifications |

### Planned Services (18+)

| Priority | Services |
|----------|---------|
| Critical | Tenant Service, Branch Service |
| High | Patient Service, Doctor Service, Appointment Service |
| High | OPD Service, IPD Service, EMR Service |
| Medium | Department, Pharmacy, Laboratory, Radiology Services |
| Medium | Billing, Payment, Subscription Services |
| Low | Report, File, Audit Services |

---

## Project Structure

```
e-hospital/
├── pom.xml                        # Parent Maven POM
├── config-server/                 # Spring Cloud Config Server
├── service-registry/              # Netflix Eureka Server
├── api-gateway/                   # Spring Cloud Gateway
├── auth-service/                  # Authentication & Authorization
├── user-service/                  # User & Staff Management
├── notification-service/          # Notifications Hub
├── docker/                        # Docker Compose + Dockerfile
│   ├── docker-compose.yml
│   ├── Dockerfile
│   └── README.md
├── e-hospital-config-repo-sample/ # Sample external config files
└── documents/                     # This documentation
```

---

## Repository Convention

- **Group ID:** `com.ehospital`
- **Parent Version:** `0.0.1-SNAPSHOT`
- **Base Package:** `com.ehospital` (per service)
- **Flyway Migration Naming:** `{service}_{yyyyMMddHHmmss}__{description}.sql`
- **API Base Path:** `/api/v1/{service-name}/`

---

[Back to Index](./index.md)
