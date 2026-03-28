# Security & Authentication

## Overview

Security is handled by the **Auth Service** using Spring Security. The system uses **stateless JWT-based authentication** (infrastructure in place, full JWT issuance to be completed) with **BCrypt** password hashing and **Role-Based Access Control (RBAC)** with 12 predefined roles.

---

## Authentication Flow

```
Client
  │
  ├── POST /api/v1/auth/register  →  Auth Service
  │       creates user, hashes password (BCrypt), assigns role
  │
  ├── POST /api/v1/auth/login     →  Auth Service
  │       validates credentials, returns token + user info
  │
  └── Subsequent requests         →  API Gateway → Target Service
          Authorization: Bearer <token>
          (JWT validation to be implemented)
```

---

## Password Hashing

Passwords are **never stored in plain text**. The system uses **BCrypt** with Spring Security's `BCryptPasswordEncoder`:

```java
@Bean
public BCryptPasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

- BCrypt automatically generates a random salt per password
- Work factor adjusts computational cost (default: 10 rounds)
- The hash is stored in `users.password_hash`

---

## Roles & RBAC

### 12 Predefined Roles

| Role | Scope | Typical Permissions |
|------|-------|---------------------|
| `SUPER_ADMIN` | Platform-wide | Full access to everything |
| `SUB_ADMIN` | Platform-wide | Delegated platform management |
| `TENANT_ADMIN` | Tenant-wide | Manage their hospital org and all branches |
| `BRANCH_ADMIN` | Branch-wide | Manage a single branch's staff and operations |
| `DOCTOR` | Branch | Clinical access — patients, EMR, prescriptions, lab orders |
| `RECEPTIONIST` | Branch | Patient registration, appointments, OPD queue |
| `PHARMACIST` | Branch | Prescription fulfillment, inventory |
| `RADIOLOGIST` | Branch | Radiology orders and reports |
| `LAB_TECHNICIAN` | Branch | Lab test processing and results |
| `NURSE` | Branch | Nursing assessments, vitals, care plans |
| `ACCOUNTANT` | Branch | Billing, invoices, financial reports |
| `PATIENT` | Self | View own records, appointments, bills |

### Role Hierarchy Summary

```
SUPER_ADMIN
  └── SUB_ADMIN
        └── TENANT_ADMIN (per tenant)
              └── BRANCH_ADMIN (per branch)
                    ├── DOCTOR
                    ├── NURSE
                    ├── RECEPTIONIST
                    ├── PHARMACIST
                    ├── RADIOLOGIST
                    ├── LAB_TECHNICIAN
                    └── ACCOUNTANT
PATIENT (self-service access)
```

### Permissions

Roles are mapped to fine-grained permissions through the `role_permissions` junction table. Permission names follow the pattern:

```
{resource}:{action}
```

**Examples:**
- `patient:read`
- `patient:write`
- `appointment:create`
- `billing:view`
- `pharmacy:dispense`

---

## Spring Security Configuration

### Security Config (`SecurityConfig.java`)

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())                        // REST API — no CSRF needed
            .sessionManagement(session ->
                session.sessionCreationPolicy(STATELESS))        // No server-side sessions
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/auth/**").permitAll()  // Public auth endpoints
                .requestMatchers("/actuator/**").permitAll()     // Health checks
                .requestMatchers("/v3/api-docs/**").permitAll()  // API docs
                .requestMatchers("/swagger-ui/**").permitAll()   // Swagger UI
                .anyRequest().authenticated()                    // Everything else requires auth
            )
            .build();
    }

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

### Public Endpoints (No Token Required)

| Endpoint Pattern | Reason |
|-----------------|--------|
| `/api/v1/auth/**` | Registration and login |
| `/actuator/**` | Health checks by load balancers |
| `/v3/api-docs/**` | OpenAPI spec access |
| `/swagger-ui/**` | Developer documentation |

---

## JWT Infrastructure

### Library

**JJWT 0.12.6** is included as a dependency. Token issuance and validation are not yet fully implemented but the database infrastructure is in place:

- `refresh_tokens` table — stores refresh tokens for rotation
- `password_reset_tokens` table — stores short-lived reset tokens

### Planned Token Flow

```
Login response:
{
  "accessToken": "<short-lived JWT, ~15 min>",
  "refreshToken": "<long-lived token, ~7 days>"
}

Refresh:
POST /api/v1/auth/refresh
{ "refreshToken": "..." }
→ New access token issued, old refresh token rotated

Logout:
POST /api/v1/auth/logout
→ Refresh token invalidated in DB
```

---

## Token Management Tables

### `refresh_tokens`

| Column | Description |
|--------|-------------|
| `token` | The refresh token string (UUID or signed JWT) |
| `user_id` | Owner of the token |
| `expires_at` | When the token expires |

Old tokens are deleted or marked invalid on refresh or logout.

### `password_reset_tokens`

| Column | Description |
|--------|-------------|
| `token` | Short-lived reset token (UUID) |
| `user_id` | User requesting the reset |
| `expires_at` | Expiry (typically 1 hour) |
| `used` | Prevents reuse of the token |

---

## Database Initializer

`DatabaseInitializer.java` seeds the database on first startup:

1. Checks if the `roles` table is empty
2. If empty, inserts all 12 predefined roles
3. Optionally seeds default permissions

This ensures the system is usable immediately after deployment without manual SQL scripts.

---

## Security Checklist (Current State)

| Feature | Status |
|---------|--------|
| BCrypt password hashing | Implemented |
| CSRF disabled (stateless API) | Implemented |
| Stateless session management | Implemented |
| Public endpoint allowlist | Implemented |
| Role table with 12 roles | Implemented |
| Permissions table | Implemented |
| Role-permission mapping | Implemented |
| User-role assignment on registration | Implemented |
| JWT access token issuance | Planned |
| JWT validation filter | Planned |
| Refresh token rotation | Planned |
| Password reset flow | Planned |

---

[Back to Index](./index.md)
