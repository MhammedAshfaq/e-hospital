# Database Schema

## Overview

All services share a single **PostgreSQL 16** database named `ehospital`. Each service owns its tables and manages them through **Flyway** migrations with service-prefixed history tables to avoid conflicts.

**Database:** `ehospital`
**Schema:** `public` (shared)
**Host:** `localhost:5432`
**Max connections per service:** 5 (HikariCP)

---

## Migration Strategy

### Naming Convention

```
{service}_{yyyyMMddHHmmss}__{description}.sql
```

**Examples:**
- `auth_20260222113224__table_set_up.sql`
- `notification_20260222125716__notification_table.sql`

### Per-Service History Tables

Each service records its own Flyway migration history in a separate table:

| Service | Flyway History Table |
|---------|---------------------|
| auth-service | `flyway_schema_history_auth` |
| user-service | `flyway_schema_history_user` |
| notification-service | `flyway_schema_history_notification` |

This allows independent schema evolution without cross-service interference.

---

## Auth Service Schema

Migration file: `auth_20260222113224__table_set_up.sql`

### `roles`

Stores the 12 predefined system roles.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `name` | VARCHAR(50) | UNIQUE, NOT NULL | Role name (e.g., `SUPER_ADMIN`) |
| `description` | TEXT | — | Human-readable description |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Record creation time |

**Seeded roles:**

| # | Role Name |
|---|-----------|
| 1 | SUPER_ADMIN |
| 2 | SUB_ADMIN |
| 3 | TENANT_ADMIN |
| 4 | BRANCH_ADMIN |
| 5 | DOCTOR |
| 6 | RECEPTIONIST |
| 7 | PHARMACIST |
| 8 | RADIOLOGIST |
| 9 | LAB_TECHNICIAN |
| 10 | NURSE |
| 11 | ACCOUNTANT |
| 12 | PATIENT |

---

### `permissions`

Fine-grained permission definitions.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `name` | VARCHAR(100) | UNIQUE, NOT NULL | Permission key (e.g., `patient:read`) |
| `description` | TEXT | — | Human-readable description |

---

### `role_permissions`

Many-to-many mapping between roles and permissions.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `role_id` | BIGINT | FK → roles.id | Role reference |
| `permission_id` | BIGINT | FK → permissions.id | Permission reference |

**Primary Key:** `(role_id, permission_id)`

---

### `users`

Core user accounts table.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `email` | VARCHAR(255) | UNIQUE, NOT NULL | Login email |
| `password_hash` | VARCHAR(255) | NOT NULL | BCrypt-hashed password |
| `phone` | VARCHAR(20) | — | Contact phone |
| `tenant_id` | BIGINT | NOT NULL | Hospital org identifier |
| `branch_id` | BIGINT | NOT NULL | Hospital branch identifier |
| `role_id` | BIGINT | FK → roles.id | Assigned role |
| `is_active` | BOOLEAN | DEFAULT TRUE | Account active flag |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Record creation time |
| `updated_at` | TIMESTAMP | DEFAULT NOW() | Last update time |

**Indexes:**

| Index | Columns | Purpose |
|-------|---------|---------|
| `idx_users_email` | `email` | Fast login lookups |
| `idx_users_tenant` | `tenant_id` | Tenant-scoped queries |
| `idx_users_branch` | `branch_id` | Branch-scoped queries |

---

### `refresh_tokens`

Stores JWT refresh tokens for token rotation.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `user_id` | BIGINT | FK → users.id | Owning user |
| `token` | TEXT | UNIQUE, NOT NULL | Refresh token value |
| `expires_at` | TIMESTAMP | NOT NULL | Token expiry time |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Issuance time |

**Indexes:**

| Index | Columns | Purpose |
|-------|---------|---------|
| `idx_refresh_tokens_user` | `user_id` | Find all tokens for a user |
| `idx_refresh_tokens_token` | `token` | Token validation lookup |

---

### `password_reset_tokens`

Short-lived tokens for the "forgot password" flow.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `user_id` | BIGINT | FK → users.id | Requesting user |
| `token` | TEXT | UNIQUE, NOT NULL | Reset token |
| `expires_at` | TIMESTAMP | NOT NULL | Expiry time |
| `used` | BOOLEAN | DEFAULT FALSE | Whether token was consumed |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Creation time |

---

## Notification Service Schema

Migration file: `notification_20260222125716__notification_table.sql`

### `notification_templates`

Reusable templates for different notification channels.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `name` | VARCHAR(100) | UNIQUE, NOT NULL | Template identifier |
| `channel` | VARCHAR(20) | NOT NULL | `EMAIL`, `SMS`, `PUSH`, `IN_APP` |
| `subject` | VARCHAR(255) | — | Email subject line |
| `body` | TEXT | NOT NULL | Template body (supports variables) |
| `variables` | JSONB | — | Expected variable keys |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Creation time |

---

### `notification_logs`

Audit trail of all sent notifications.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `user_id` | BIGINT | NOT NULL | Recipient user ID |
| `template_id` | BIGINT | FK → notification_templates.id | Used template |
| `channel` | VARCHAR(20) | NOT NULL | Delivery channel |
| `recipient` | VARCHAR(255) | NOT NULL | Email/phone/device token |
| `status` | VARCHAR(20) | NOT NULL | `SENT`, `FAILED`, `PENDING` |
| `error_message` | TEXT | — | Failure reason if status = FAILED |
| `sent_at` | TIMESTAMP | — | Delivery timestamp |
| `created_at` | TIMESTAMP | DEFAULT NOW() | Record creation time |

---

### `notification_preferences`

Per-user notification channel preferences.

| Column | Type | Constraints | Description |
|--------|------|-------------|-------------|
| `id` | BIGSERIAL | PK | Auto-increment ID |
| `user_id` | BIGINT | UNIQUE, NOT NULL | User reference |
| `email_enabled` | BOOLEAN | DEFAULT TRUE | Allow email notifications |
| `sms_enabled` | BOOLEAN | DEFAULT TRUE | Allow SMS notifications |
| `push_enabled` | BOOLEAN | DEFAULT TRUE | Allow push notifications |
| `updated_at` | TIMESTAMP | DEFAULT NOW() | Last preference update |

---

## Entity Relationship Summary

```
roles ──────────────────────────────────────────┐
  │ 1                                            │ M
  │                                              │
role_permissions ←── permissions               users
                                                  │
                                    ┌─────────────┤
                                    │             │
                             refresh_tokens  password_reset_tokens
```

---

## Database Access

**pgAdmin UI:** http://localhost:5050

**Direct connection:**

```
Host:     localhost
Port:     5432
Database: ehospital
Username: (set via POSTGRES_USER env var)
Password: (set via POSTGRES_PASSWORD env var)
```

---

[Back to Index](./index.md)
