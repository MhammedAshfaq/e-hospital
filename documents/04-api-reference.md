# API Reference

All APIs are accessible through the API Gateway at `http://localhost:8080`.

> **Swagger UI (aggregated):** http://localhost:8080/swagger-ui.html

---

## Auth Service — `/api/v1/auth`

Base URL: `http://localhost:8080/api/v1/auth`

Direct service URL: `http://localhost:8081/api/v1/auth`

---

### POST `/api/v1/auth/register`

Register a new user account.

**Authentication:** Public (no token required)

**Request Body**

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

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `email` | String | Yes | Unique user email address |
| `password` | String | Yes | Plain text (hashed with BCrypt server-side) |
| `phone` | String | No | Contact phone number |
| `tenantId` | Long | Yes | ID of the hospital organization |
| `branchId` | Long | Yes | ID of the hospital branch |
| `roleName` | String | Yes | One of the 12 predefined roles (see [Security Guide](./07-security.md)) |

**Response — 200 OK**

```json
{
  "userId": 1,
  "email": "admin@hospital.com",
  "role": "SUPER_ADMIN",
  "message": "User registered successfully"
}
```

**Response — 400 Bad Request** (email already exists, invalid role, etc.)

```json
{
  "error": "Email already in use",
  "status": 400
}
```

---

### POST `/api/v1/auth/login`

Authenticate a user and receive a session token.

**Authentication:** Public (no token required)

**Request Body**

```json
{
  "email": "admin@hospital.com",
  "password": "securePassword123"
}
```

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| `email` | String | Yes | Registered email address |
| `password` | String | Yes | User's password |

**Response — 200 OK**

```json
{
  "userId": 1,
  "email": "admin@hospital.com",
  "role": "SUPER_ADMIN",
  "message": "Login successful"
}
```

**Response — 401 Unauthorized**

```json
{
  "error": "Invalid credentials",
  "status": 401
}
```

---

## User Service — `/api/v1/users`

Base URL: `http://localhost:8080/api/v1/users`

> **Status:** Scaffold only. Endpoints not yet implemented.

---

## Notification Service — `/api/v1/notifications`

Base URL: `http://localhost:8080/api/v1/notifications`

> **Status:** Scaffold only. Endpoints not yet implemented.

---

## Gateway System Endpoints

These are internal routing endpoints exposed by the API Gateway.

| Endpoint | Purpose |
|----------|---------|
| `GET /swagger-ui.html` | Aggregated Swagger UI |
| `GET /auth-service/v3/api-docs` | Auth Service OpenAPI spec (JSON) |
| `GET /user-service/v3/api-docs` | User Service OpenAPI spec (JSON) |
| `GET /notification-service/v3/api-docs` | Notification Service OpenAPI spec (JSON) |
| `GET /fallback` | Circuit breaker fallback response |

---

## Planned Endpoints (Upcoming Services)

| Service | Base Path | Key Operations |
|---------|-----------|---------------|
| Tenant Service | `/api/v1/tenants` | CRUD for hospital organizations |
| Branch Service | `/api/v1/branches` | CRUD for hospital branches |
| Patient Service | `/api/v1/patients` | Patient registration, search, profiles |
| Doctor Service | `/api/v1/doctors` | Doctor profiles, schedules, specializations |
| Appointment Service | `/api/v1/appointments` | Book, cancel, reschedule appointments |
| OPD Service | `/api/v1/opd` | Outpatient department encounters |
| IPD Service | `/api/v1/ipd` | Inpatient admissions and discharges |
| EMR Service | `/api/v1/emr` | Electronic medical records |
| Pharmacy Service | `/api/v1/pharmacy` | Prescription and dispensing |
| Laboratory Service | `/api/v1/lab` | Test orders and results |
| Radiology Service | `/api/v1/radiology` | Imaging orders and reports |
| Billing Service | `/api/v1/billing` | Invoices and payment tracking |

---

## Common HTTP Response Codes

| Code | Meaning |
|------|---------|
| 200 | OK — request succeeded |
| 201 | Created — resource created |
| 400 | Bad Request — validation error |
| 401 | Unauthorized — missing or invalid token |
| 403 | Forbidden — insufficient role |
| 404 | Not Found — resource does not exist |
| 409 | Conflict — duplicate resource (e.g., email already registered) |
| 500 | Internal Server Error |
| 503 | Service Unavailable — circuit open (gateway fallback) |

---

[Back to Index](./index.md)
