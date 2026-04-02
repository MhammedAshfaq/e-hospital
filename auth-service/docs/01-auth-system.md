# Auth Service PRD + Technical Design (SaaS, Microservices)


> This document **replaces** the old “09-auth0system” design. It is written for a **multi-tenant SaaS backend** where the **auth-service** owns identity, sessions, roles, permissions, and admin hierarchy (Super Admin → Sub Admin → Action Admins / Tenant Admins).


---


## 1. Problem Statement


The old document assumes “direct permissions in JWT” and “roles are identity only”. Your SaaS needs:


- **Organized admin actions** (Billing, Reporting, Compliance, Support, …) represented as **Action Admin roles**.
- A proper **RBAC** model: **Users ↔ Roles ↔ Permissions (N↔N)** + optional user-level overrides.
- **Session management per device**: one user can login on multiple devices, each device has an independent session and refresh token lifecycle.
- Ability to **seed** Super Admin + initial roles via migrations.
- Avoid putting large or sensitive permission sets into JWT.


---


## 2. Goals / Non-Goals


### Goals


- **Platform Admin hierarchy**
 - **SUPER_ADMIN** (platform owner) created via migration.
 - Can create **SUB_ADMIN** and **ACTION_ADMINS** (e.g. `BILLING_ADMIN`, `REPORTING_ADMIN`, `COMPLIANCE_ADMIN`, `SUPPORT_ADMIN`).
- **Tenant-side admin**
 - **TENANT_ADMIN** can manage staff inside the tenant (if permitted).
- **RBAC**
 - Roles + permissions (N↔N), and user-role assignments (N↔N).
 - Optional direct user permissions (allow/deny) for edge cases.
- **Sessions**
 - Multi-device login with per-device sessions.
 - Refresh token rotation, per-session revocation, logout-all.
 - Device limits (policy), suspicious session detection hooks.
- **Auth APIs**
 - Login, refresh, logout (current device), logout all devices.
 - Forgot password, reset password, change password.
 - Update profile information.
 - Notification preferences (enable/disable email/push).


### Non-Goals (for now)


- Social login / SSO.
- Fine-grained ABAC (attribute-based access control) beyond RBAC + scoped constraints.
- Full IAM policy language (like AWS IAM). We keep it practical.


---


## 3. Personas & Admin Types (Platform vs Tenant)


### 3.1 Principals


We treat two “principal” types (consistent with your codebase today):


- **Platform principals**: `admin` (Super/Sub/Action Admin)
- **Tenant principals**: `user` (Tenant Admin + staff)


### 3.2 Platform Admin Roles (examples)


These are **roles** (not hardcoded enums) so you can add new “action admins” without code changes:


- `SUPER_ADMIN` (special: always allowed)
- `SUB_ADMIN`
- `BILLING_ADMIN`
- `REPORTING_ADMIN`
- `COMPLIANCE_ADMIN`
- `SUPPORT_ADMIN`


### 3.3 Tenant Roles (examples)


- `TENANT_ADMIN`
- `BRANCH_ADMIN`
- `DOCTOR`, `NURSE`, `RECEPTIONIST`, etc.


> Note: You can still keep `UserRole` enum for UI categorization, but **authorization** must come from RBAC roles/permissions.


---


## 4. Authorization Model (N↔N RBAC + Overrides)


### 4.1 Data Model (conceptual)


```mermaid
erDiagram
 ADMIN ||--o{ SESSION : "has"
 USER  ||--o{ SESSION : "has"


 ROLE ||--o{ ROLE_PERMISSION : "grants"
 PERMISSION ||--o{ ROLE_PERMISSION : "is-in"


 ADMIN ||--o{ PRINCIPAL_ROLE : "assigned"
 USER  ||--o{ PRINCIPAL_ROLE : "assigned"
 ROLE  ||--o{ PRINCIPAL_ROLE : "to"


 ADMIN ||--o{ PRINCIPAL_PERMISSION : "override"
 USER  ||--o{ PRINCIPAL_PERMISSION : "override"
 PERMISSION ||--o{ PRINCIPAL_PERMISSION : "for"
```


### 4.2 Key Concepts


- **Permission**: atomic capability, e.g. `tenants.read`, `billing.invoices.write`.
- **Role**: named bundle of permissions, e.g. `BILLING_ADMIN`.
- **PrincipalRole**: assign role(s) to a principal (admin or user).
- **PrincipalPermission override (optional)**:
 - **ALLOW**: grants permission even if role lacks it.
 - **DENY**: blocks permission even if role grants it.
 - Use sparingly for exceptional cases.


### 4.3 Scoping rules (critical in SaaS)


Each permission has a **scope**:


- **PLATFORM**: can only be used by platform principals (admins) and typically not tenant-scoped.
- **TENANT**: permission applies within a tenant.
- **BRANCH** (optional): permission applies within a branch.


Additionally, token contains **tenant context** where required:


- Platform admins have `tenant_id = null`.
- Tenant users have `tenant_id = <uuid>`.


### 4.4 Effective permission evaluation (order)


1. If principal has role `SUPER_ADMIN` ⇒ **ALLOW all** (platform only).
2. Compute permissions from roles.
3. Apply principal overrides:
  - If explicit **DENY** exists ⇒ deny.
  - Else if explicit **ALLOW** exists ⇒ allow.
4. Enforce scope constraints:
  - Tenant permissions require `tenant_id` and must match resource tenant.


---


## 5. Token Strategy (Don’t put permissions in JWT)


### 5.1 Why not permissions in JWT?


- Permission lists can be large and change frequently (role updates, compliance changes).
- JWT is long-lived for its \(exp\) window; changes wouldn’t take effect until refresh.
- Token bloat affects gateway and downstream services.


### 5.2 Recommended approach


- **Access token**: short-lived JWT, contains **identity + session** (and role names), not full permission lists.
- **Refresh token**: in the **current platform implementation**, a **signed JWT** with a **separate** HMAC key (`auth.jwt.refresh-secret`); the server stores the current refresh **`jti`** on the session row (`sessions.refresh_token_jti`), not the full token. See **§6.3 Platform login LLD**.
- **Authorization decisions**:
 - API Gateway validates JWT signature and expiry.
 - Gateway may call auth-service (or use a cache) for **permission check / introspection** where needed.


### 5.3 Access token claims (minimum — target vs implemented)


**Implemented today (platform admin, `auth-service`)** uses claim **`admin_type`** (not `ptype`), **no** `aud`, **no** `perm_ver` in the token. Example shape:


```json
{
 "sub": "admin-uuid",
 "iss": "auth-service",
 "sid": "session-uuid",
 "admin_type": "PLATFORM_ADMIN",
 "email": "admin@example.com",
 "roles": ["PLATFORM_ADMIN", "SUB_ADMIN"],
 "tenant_id": null,
 "iat": 1711612345,
 "exp": 1711613245
}
```


**Future / richer model** (optional) may add:


```json
{
 "sub": "principal-id",
 "ptype": "ADMIN|USER",
 "tenant_id": "uuid-or-null",
 "sid": "session-id",
 "roles": ["ROLE_NAME_1", "ROLE_NAME_2"],
 "perm_ver": 12,
 "iss": "auth-service",
 "iat": 1711612345,
 "exp": 1711613245
}
```


- `sid` is the session id for fast revocation checks.
- `perm_ver` (if adopted) would be incremented when roles/permissions change for that principal so gateways can force re-auth.


---


## 6. Session Management (Multi-Device, Refresh Rotation)


Your Prisma draft already has a good base: a `session` table with `refreshToken`, `deviceId`, metadata, and `scope` to link to either admin or user.


### 6.1 Session rules


- **One active session per (platform admin, device)**
 - Same admin logging in from 3 devices ⇒ up to 3 active session rows (one per distinct `X-Device-Id`).
 - **Re-login on the same device** (same `X-Device-Id` while the session is still active): the existing session row is **updated** (new JWTs, new refresh `jti`, refreshed metadata/expiry) instead of inserting a duplicate row.
- **Refresh token rotation**
 - Each refresh call issues a **new refresh token** and invalidates the old one.
 - Detect replay: if an old refresh token is used after rotation ⇒ revoke the entire session (or all sessions) as a security event.
- **Session revocation**
 - Logout current device ⇒ revoke only that session.
 - Logout all ⇒ revoke all sessions for that principal.
- **Device limits**
 - Configurable: reject login, auto-logout oldest, or prompt user to select a device to revoke.


### 6.2 Device identity


Store:


- `deviceId` (client-generated stable UUID per install, best)
- `userAgent`, `ipAddress`, `deviceName`
- Optional `fcmToken` for push notifications (per device)


**Recommended server-side extraction**


- use a reusable request decorator/resolver pattern instead of parsing device fields in every controller
- Spring Boot equivalent:
 - `@CurrentDevice DeviceContext`
 - `HandlerMethodArgumentResolver`
 - shared `DeviceMetadataExtractor`


**Suggested request sources**


- `deviceId` -> `X-Device-Id`
- `deviceName` -> `X-Device-Name`
- `fcmToken` -> `X-Fcm-Token`
- `userAgent` -> `User-Agent`
- `ipAddress` -> `X-Forwarded-For`, then `X-Real-IP`, then `remoteAddr`


### 6.3 Platform login LLD (auth-service, current implementation)


This subsection describes the **implemented** platform-admin login stack in `auth-service` today (JWT access + JWT refresh, device headers, `sessions` table). Tenant user login may follow the same pattern later; this LLD is explicit about what the code does **now**.


#### 6.3.1 Scope


- **Principal**: platform `admin` only (`sessions.admin_id` → `admin.id`).
- **Session scope**: `SessionScope.PLATFORM` for rows created by login.
- **RBAC**: roles are loaded from `admin_role` / `role`; at least one active role is required to log in.


#### 6.3.2 HTTP contract (login)


| Item | Value |
|------|--------|
| Method / path | `POST /api/v1/auth/login` (service); gateway may expose e.g. `/api/v1/auth-service/...` depending on route config |
| Body | `LoginRequest`: `email`, `password` |
| Required headers | `X-Device-Id` (stable per install), `X-Device-Name` |
| Optional headers | `X-Fcm-Token`, `User-Agent`; IP from forwarded headers when `auth.device.trust-forwarded-headers` is enabled |


#### 6.3.3 HTTP contract (refresh)


| Item | Value |
|------|--------|
| Method / path | `POST /api/v1/auth/refresh` |
| Body | `RefreshTokenRequest`: `refreshToken` (full JWT string, not hashed) |


#### 6.3.4 Response (`AuthResponse`)


| Field | Meaning |
|-------|---------|
| `adminId` | Platform admin UUID |
| `email` | Admin email |
| `adminType` | e.g. reflects platform admin category in API responses |
| `adminRoles` | Active role name strings (e.g. `PLATFORM_ADMIN`, `SUB_ADMIN`) |
| `sessionId` | Server session UUID (`sid` in JWT) |
| `accessToken` | Short-lived JWT (Bearer) |
| `refreshToken` | Long-lived JWT used only on `/refresh` |
| `accessTokenExpiresInSeconds` | From `auth.jwt.access-token-ttl-seconds` |
| `refreshTokenExpiresInSeconds` | From `auth.jwt.refresh-token-ttl-seconds` |


#### 6.3.5 JWT access token


- **Signed with** `auth.jwt.secret` (HMAC-SHA256 after key normalization).
- **Verified with** the same secret in `JwtService.parse` (e.g. `JwtAuthenticationFilter`).
- **Issuer** `iss`: `auth.jwt.issuer` (default `auth-service`).
- **Registered / custom claims** (subset):


| Claim | Description |
|-------|-------------|
| `sub` | Admin id (UUID string) |
| `iss` | Issuer |
| `exp` / `iat` | Standard JWT times |
| `admin_type` | Platform admin type string (e.g. enum name such as `PLATFORM_ADMIN`) |
| `sid` | Session id (UUID string) |
| `roles` | String array of role names |
| `email` | Admin email |
| `tenant_id` | Omitted for platform admins when null |


- **Not stored** in the database.
- **Must not** carry `token_use: refresh`; if present, `parse` rejects the token so refresh JWTs cannot be used as Bearer access tokens.


#### 6.3.6 JWT refresh token


- **Signed with a separate key** `auth.jwt.refresh-secret` (not the access secret).
- **Verified only** in `JwtService.parseRefreshToken` using that key.
- **Claims** include `token_use: "refresh"`, standard **`jti`** (JWT ID) matching the server-side session binding, plus `admin_type`, `sid`, `email`, `sub` (admin id).
- **Client** stores and sends the **raw** JWT string on `/refresh` (no hashing on the wire).
- **Rotation**: each successful refresh issues a **new** `jti`, updates `sessions.refresh_token_jti`, and returns new access + refresh JWTs.


#### 6.3.7 Database: `sessions` row (relevant columns)


| Column | Purpose |
|--------|---------|
| `id` | Session id (`sid` in JWT) |
| `admin_id` | Platform admin |
| `scope` | e.g. `PLATFORM` |
| `refresh_token_jti` | Current refresh JWT **`jti`** (unique); binds the active refresh credential to this row |
| `device_id`, `device_name`, `ip_address`, `user_agent`, `fcm_token` | Device metadata |
| `expires_at` | Session/refresh validity window (aligned with refresh TTL policy) |
| `active`, `revoked_at` | Revocation and listing |


Access tokens are **not** persisted.


#### 6.3.8 Login algorithm (implemented)


1. Resolve admin by email; verify password and `UserStatus.ACTIVE`.
2. Load active role names; fail if none.
3. Generate a new **`jti`** (UUID) for this refresh cycle.
4. **Session reuse**: if `X-Device-Id` is non-blank and an **active** session exists for `(admin_id, device_id)`, **update** that row (metadata, `refresh_token_jti`, `expires_at`, clear `revoked_at`, keep `active`). Otherwise **insert** a new session.
5. Persist session, then mint **access JWT** and **refresh JWT** (refresh uses the separate signing key).
6. Update admin last-login fields; return `AuthResponse`.


#### 6.3.9 Refresh algorithm (implemented)


1. `parseRefreshToken` verifies signature (refresh secret), issuer, expiry, and `token_use == refresh`.
2. Load session by `sessionId` + `refresh_token_jti` + `active`; ensure `admin_id` matches JWT `sub`.
3. Reject if session expired, revoked, or admin inactive/deleted.
4. Issue new `jti`, update session row, mint new access + refresh JWTs; return `AuthResponse`.


#### 6.3.10 Configuration (`auth-service` bootstrap / config server)


Typical keys (see `auth-service` `application.yml`):


```yaml
auth:
 jwt:
   secret: ${JWT_SECRET:...}
   refresh-secret: ${REFRESH_SECRET:...}
   issuer: auth-service
   access-token-ttl-seconds: 900
   refresh-token-ttl-seconds: 2592000
```


#### 6.3.11 Conceptual model (multi-device)


```text
One platform admin
 -> Session A (sid-1, device X) -> access JWT A + refresh JWT A
 -> Session B (sid-2, device Y) -> access JWT B + refresh JWT B
Re-login on device X updates Session A (same sid), new JWTs, new jti.
```


### 6.4 Session flows (sequence — platform admin)


```mermaid
sequenceDiagram
 participant C as Client (Device)
 participant A as Auth Service
 participant G as API Gateway


 C->>A: POST /api/v1/auth/login<br/>Body: email, password<br/>Headers: X-Device-Id, X-Device-Name, ...
 A->>A: verify credentials + roles
 A->>A: upsert session by (admin, deviceId) + store refresh_token_jti
 A-->>C: access JWT + refresh JWT (AuthResponse)


 C->>G: API request Authorization: Bearer access JWT
 G->>G: validate JWT (access secret) + route
 G-->>C: upstream response


 C->>A: POST /api/v1/auth/refresh { refreshToken }
 A->>A: verify refresh JWT (refresh secret) + active session + jti match
 A->>A: rotate jti + issue new tokens
 A-->>C: new access JWT + new refresh JWT
```


---


## 7. Password & Account Flows


### 7.1 Forgot password


- Request: `POST /api/v1/auth/forgot-password` with email.
- Auth-service generates a single-use token (stored hashed) with short expiry (e.g. 15 minutes).
- Send email via notification-service (event message).


### 7.2 Reset password


- `POST /api/v1/auth/reset-password` with reset token + new password.
- Invalidate all sessions for that principal (security best practice).


### 7.3 Change password (authenticated)


- `POST /api/v1/auth/change-password`
- Optionally revoke all other sessions except current device.


### 7.4 Generic verification flow


The auth-service should use one reusable verification flow instead of separate tables for each use case. This allows the same design to support:


- admin password reset
- tenant user password reset
- admin email verification
- tenant user email verification
- admin mobile verification
- tenant user mobile verification
- SMS OTP verification through Twilio later


**Core idea**


- create one `verification_tokens` record per verification request
- store only the hashed token/OTP value
- link the record to a principal using `principal_type` + `principal_id`
- identify the business purpose using `verification_type`
- identify the delivery channel using `channel`


**Verification flow**


1. Client requests a verification action, such as forgot password or phone verification.
2. Auth-service identifies the principal (`ADMIN` or `USER`).
3. Auth-service invalidates older pending verification records for the same purpose if needed.
4. Auth-service generates a random token or OTP.
5. Auth-service stores only the hashed value in `verification_tokens`.
6. Auth-service sends the plain token/OTP to the delivery channel:
  - email for password reset / email verification
  - SMS for mobile verification / OTP
7. Client submits the token/OTP back to auth-service.
8. Auth-service hashes the submitted value and verifies:
  - matching record exists
  - `status = PENDING`
  - token is not expired
  - token has not already been used
9. Auth-service marks the record as `USED` and completes the business action.


**Status lifecycle**


- `PENDING` -> newly created and usable
- `USED` -> successfully consumed
- `EXPIRED` -> no longer valid after expiry time
- `CANCELLED` -> replaced or invalidated by a newer request


**Example 1: Admin password reset**


```text
1. Admin submits email to /auth/forgot-password
2. Auth-service creates verification_tokens row:
  principal_type = ADMIN
  principal_id   = 550e8400-e29b-41d4-a716-446655550001
  verification_type = PASSWORD_RESET
  channel = EMAIL
  target_value = super-admin@ehospital.com
3. Auth-service sends reset token to email
4. Admin submits token + new password to /auth/reset-password
5. Auth-service validates token, marks row USED, updates password, revokes sessions
```


**Example 2: Tenant user mobile verification**


```text
1. Tenant user submits mobile number for verification
2. Auth-service creates verification_tokens row:
  principal_type = USER
  principal_id   = 2b6b8d52-3f11-4f87-a2d7-2e7f9f2c4d90
  verification_type = PHONE_VERIFICATION
  channel = SMS
  target_value = +919876543210
  token_hash = hash(482913)
3. Auth-service sends plain OTP `482913` through Twilio
4. Plain OTP is never stored in the database
5. User submits OTP back to verify endpoint
6. Auth-service hashes submitted OTP and compares it with `verification_tokens.token_hash`
7. If valid, auth-service marks row USED and marks mobile as verified
```


---


## 8. Admin Management Requirements (Super Admin → Sub/Admins)


### 8.1 Seeded Super Admin


- Create at migration time:
 - 1 `admin` record for `SUPER_ADMIN`
 - Default roles + permissions


### 8.2 Create sub-admins and action admins


Super admin can:


- Create platform admin accounts (sub-admin, action admins).
- Assign one or more roles:
 - Example: `SUPPORT_ADMIN` + `REPORTING_ADMIN` for a combined operator.


### 8.3 Tenant admin onboarding


Platform admins (with appropriate permission) can:


- Create a `tenant`.
- Create first `TENANT_ADMIN` user for that tenant.
- Assign tenant roles (e.g. `TENANT_ADMIN`) and/or tenant-scoped permissions.


---


## 9. API Surface (Auth Service)


All paths follow: `/api/v1/auth-service/...` (adapt to your gateway routing convention).


### 9.1 Auth & sessions


- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/logout` (current session)
- `POST /api/v1/auth/logout-all`
- `GET  /api/v1/auth/sessions` (list active sessions)
- `DELETE /api/v1/auth/sessions/{sid}` (revoke one device)


### 9.2 Password & profile


- `POST /api/v1/auth/forgot-password`
- `POST /api/v1/auth/reset-password`
- `POST /api/v1/auth/change-password`
- `PATCH /api/v1/auth/profile` (update info)
- `PATCH /api/v1/auth/notifications` (enable/disable push/email)


### 9.3 RBAC management (platform + tenant)


- `GET /api/v1/rbac/permissions`
- `GET /api/v1/rbac/roles`
- `POST /api/v1/rbac/roles` (create role)
- `PUT /api/v1/rbac/roles/{roleId}` (update role)
- `PUT /api/v1/rbac/roles/{roleId}/permissions` (set permissions)
- `PUT /api/v1/rbac/principals/{ptype}/{principalId}/roles` (assign roles)
- `PUT /api/v1/rbac/principals/{ptype}/{principalId}/permission-overrides` (allow/deny)


### 9.4 Gateway authorization hook


- `POST /api/v1/auth/introspect`
 - Input: access token (or parsed claims) + required permission + resource scope info.
 - Output: allow/deny + reason + optional cache TTL.


---


## 10. Permission Catalog (examples)


### Platform permissions


- `platform.admins.read`
- `platform.admins.write`
- `platform.tenants.read`
- `platform.tenants.write`
- `platform.billing.read`
- `platform.billing.write`
- `platform.reports.read`
- `platform.compliance.read`
- `platform.support.tickets.read`
- `platform.support.tickets.write`


### Tenant permissions


- `tenant.users.read`
- `tenant.users.write`
- `tenant.billing.read`
- `tenant.reports.read`


---


## 11. Data Requirements (Minimum Tables)


The current auth-service implementation already contains the core platform RBAC tables. To fully support the target N↔N RBAC + session design across platform and tenant principals, the following table set is needed:


- `permission` (id, key, scope, description, category, isActive)
- `role` (id, key/name, scope, isSystem, tenantId nullable)
- `role_permission` (roleId, permissionId)
- `principal_role` (principalType, principalId, roleId, tenantId nullable)
- `principal_permission` (principalType, principalId, permissionId, effect ALLOW/DENY)


> This avoids storing raw permissions JSON on the user/admin rows, and it cleanly supports action admins.


### 11.1 Current auth-service table design (implemented)


The current auth-service domain layer already defines the following RBAC tables for platform principals:


#### `admins`


- Stores the platform principal record.
- Key fields:
 - `id`
 - `email`
 - `password_hash`
 - `is_email_verified`
 - `first_name`, `last_name`, `mobile`, `country`, `state`, `postcode`, `profile_image`
 - `status`
 - `last_login_at`, `last_login_ip`, `last_login_device`
 - `is_push_notification`, `is_email_notification`
 - `deleted_at`
 - `created_at`, `created_by`, `updated_at`
- Current indexes:
 - `idx_admin_email`
 - `idx_admin_status`
 - `idx_admin_deleted_at`


#### `roles`


- Stores reusable role definitions.
- Key fields:
 - `id`
 - `name` (`RoleTypes`)
 - `scope` (`SessionScope`: `PLATFORM`, `TENANT`)
 - `description`
 - `active`
 - `created_at`, `updated_at`
- Current indexes:
 - `idx_roles_name`
 - `idx_roles_scope`
 - `idx_roles_active`


#### `permissions`


- Stores atomic permission definitions.
- Key fields:
 - `id`
 - `code`
 - `description`
 - `scope` (`SessionScope`)
 - `created_at`, `updated_at`
- Current indexes:
 - `idx_permissions_code`
 - `idx_permissions_scope`


#### `role_permissions`


- Join table for **Role ↔ Permission** (N↔N).
- Key fields:
 - `id`
 - `role_id`
 - `permission_id`
 - `created_at`
- Current indexes:
 - `idx_role_permissions_role_id`
 - `idx_role_permissions_permission_id`


#### `admin_roles`


- Join table for **Admin ↔ Role** (N↔N).
- Key fields:
 - `id`
 - `admin_id`
 - `role_id`
 - `active`
 - `created_at`, `updated_at`
- Current indexes:
 - `idx_admin_roles_admin_id`
 - `idx_admin_roles_role_id`
 - `idx_admin_roles_active`


#### `verification_tokens`


- Stores reusable verification records for password reset, email verification, and phone/SMS verification.
- Key fields:
 - `id`
 - `principal_type` (`ADMIN` or `USER`)
 - `principal_id`
 - `verification_type` (`PASSWORD_RESET`, `EMAIL_VERIFICATION`, `PHONE_VERIFICATION`)
 - `channel` (`EMAIL`, `SMS`)
 - `target_value` (email address or phone number)
 - `token_hash`
 - `status` (`PENDING`, `USED`, `EXPIRED`, `CANCELLED`)
 - `attempt_count`
 - `expires_at`
 - `used_at`
 - `created_at`, `updated_at`
- Current indexes:
 - `idx_verification_tokens_principal`
 - `idx_verification_tokens_token_hash`
 - `idx_verification_tokens_expires_at`
 - `idx_verification_tokens_status`


**Recommended usage**


- password reset uses:
 - `verification_type = PASSWORD_RESET`
 - `channel = EMAIL`
- mobile OTP verification uses:
 - `verification_type = PHONE_VERIFICATION`
 - `channel = SMS`


### 11.2 Current enums in auth-service


#### `RoleTypes`


- `PLATFORM_ADMIN`
- `SUB_ADMIN`
- `COMPLIANCE_ADMIN`
- `SUPPORT_ADMIN`


#### `SessionScope`


- `PLATFORM`
- `TENANT`


#### `UserStatus`


- `ACTIVE`
- `INACTIVE`
- `SUSPENDED`
- `PENDING_VERIFICATION`
- `DELETED`


#### `PrincipalType`


- `ADMIN`
- `USER`


#### `VerificationType`


- `PASSWORD_RESET`
- `EMAIL_VERIFICATION`
- `PHONE_VERIFICATION`


#### `VerificationChannel`


- `EMAIL`
- `SMS`


#### `VerificationStatus`


- `PENDING`
- `USED`
- `EXPIRED`
- `CANCELLED`


### 11.3 Recommended alignment for session table


The current document’s session strategy should be implemented with a dedicated `session` table linked to a principal by scope:


- `id`
- `scope` (`PLATFORM` or `TENANT`)
- `admin_id` or `user_id`
- `device_id`
- `refresh_token_jti` (current refresh JWT `jti`, unique; see §6.3)
- `device_name`
- `ip_address`
- `user_agent`
- optional `fcm_token`
- `expires_at`
- `revoked_at` / `active` flag if you want explicit revocation state
- `created_at`, `updated_at`


This keeps the design consistent with the earlier rule: **tokens are session-scoped, not user-scoped**.


---


## 12. Operational Requirements


### 12.1 Audit log


The auth-service should produce audit events for all security-sensitive actions. These logs are required for troubleshooting, compliance review, and security investigations.


Minimum audit events:


- login success / login failure
- refresh success / refresh rejection
- logout current device / logout all devices
- session revoked by user or admin
- password change
- forgot-password request
- password reset success / reset token failure
- role assignment / role removal
- permission assignment / permission removal
- account status changes (`ACTIVE`, `SUSPENDED`, `DELETED`)


Recommended audit fields:


- `event_id`
- `event_type`
- `principal_id`
- `principal_type`
- `target_principal_id` if action was performed on another account
- `session_id`
- `tenant_id`
- `ip_address`
- `user_agent`
- `device_id`
- `performed_by`
- `created_at`
- `metadata` JSON for additional context


### 12.2 Rate limiting


Rate limiting should be added at the API Gateway and optionally reinforced in auth-service for critical endpoints. This can be integrated later, but the design should reserve this behavior now.


Endpoints that must be rate-limited:


- `POST /auth/login`
- `POST /auth/refresh`
- `POST /auth/forgot-password`
- `POST /auth/reset-password`
- `POST /auth/change-password`


Recommended strategy:


- **Login**
 - limit by IP address
 - limit by email / username
 - apply stricter temporary block after repeated failures
- **Refresh**
 - limit by `session (sid)` and IP address
 - reject refresh storms from the same session
- **Forgot password**
 - limit by email and IP address to prevent abuse and email flooding
- **Reset password**
 - limit by reset token and IP address


Recommended response behavior:


- return `429 Too Many Requests`
- include retry metadata where possible
- log the event for monitoring


### 12.3 Background jobs


Background jobs are required to keep the auth system clean and secure. These can run as scheduled jobs inside auth-service or via a worker process later.


Required jobs:


- **Expire old sessions**
 - mark sessions inactive when `expires_at` is reached
- **Cleanup revoked sessions**
 - delete or archive revoked / expired sessions older than retention policy
- **Cleanup reset tokens**
 - remove expired forgot-password and reset-password tokens
- **Cleanup stale verification tokens**
 - remove expired email verification or invite tokens if those flows are introduced
- **Security anomaly review hooks**
 - flag suspicious login patterns for later monitoring integration


Recommended retention approach:


- keep active and recently revoked sessions for operational visibility
- archive or purge security records only after the defined retention window
- keep audit logs longer than session rows


### 12.4 Security baseline


The following security controls define the production baseline for auth-service.


Token and credential rules:


- store refresh tokens only as **hashed values**
- never store access tokens in the database
- never store tokens on the `admin` or `user` table
- hash passwords using a strong password hashing algorithm such as `Argon2` or `BCrypt`
- invalidate reset tokens after first successful use


Session and token lifecycle rules:


- use short-lived access tokens
- use long-lived refresh tokens bound to a single `session (sid)`
- rotate refresh tokens on every refresh request
- detect refresh token replay and revoke the affected session immediately
- optionally revoke all sessions for the principal if replay indicates compromise


Operational security rules:


- revoke all sessions after password reset
- optionally revoke all other sessions after password change
- block suspended or deleted principals from login and refresh
- record `ipAddress`, `userAgent`, and `deviceId` for device-aware security decisions
- protect auth endpoints with TLS only
- avoid returning detailed error messages that reveal whether an email exists


Future security integrations:


- brute-force detection
- suspicious device / geo-location alerts
- MFA / OTP for sensitive accounts
- SIEM or centralized audit pipeline integration
- risk-based authentication for high-value admin actions


---


## 13. Acceptance Criteria


- Super admin can create: sub-admin + action admins, assign roles, and those roles grant correct permissions.
- A principal can hold multiple roles (N↔N).
- Permissions can be updated and take effect **immediately** (via introspection / perm_ver).
- A user can login from multiple devices; revoking one session does not impact others.
- Refresh token rotation works; replayed refresh token triggers session revocation.
- Forgot/reset/change password flows work; reset invalidates sessions.


---


*Last updated: 2026-03-31*



