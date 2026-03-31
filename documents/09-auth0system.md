# Auth System Implementation Plan (Simplified)

> Direct user permissions. SUPER_ADMIN has all permissions (empty = implicit all). SUB_ADMIN & TENANT_ADMIN assigned by admins. Multi-device sessions. Tenant-isolated permissions.

---

## 1. Architecture Overview

### Core Principles

1. **Direct User Permissions** — Each user has their own permission set. No role-based indirection.
2. **SUPER_ADMIN = Implicit All** — Empty permission list means all permissions
3. **SUB_ADMIN** — Explicit permissions assigned by SUPER_ADMIN
4. **TENANT_ADMIN** — Tenant-isolated permissions, assigned by SUPER_ADMIN or SUB_ADMIN
5. **Roles are Identity Only** — Roles (DOCTOR, RECEPTIONIST, etc.) for categorization/identity, not permission control
6. **Tenant Isolation** — TENANT_ADMIN, BRANCH_ADMIN, and department staff only see their tenant's permissions
7. **Stateless JWT** — All permissions encoded in token; no DB lookups needed at runtime
8. **Multi-Device Support** — Track separate sessions per device

---

## 2. User Hierarchy

```
SUPER_ADMIN (Platform Admin)
    ├─ Full access (implicit)
    └─ Can assign permissions to:
        ├─ SUB_ADMIN (Platform)
        └─ TENANT_ADMIN (Tenant)

SUB_ADMIN (Platform Admin)
    ├─ Only assigned permissions
    └─ Can assign permissions to:
        ├─ Other SUB_ADMIN
        └─ TENANT_ADMIN

TENANT_ADMIN (Tenant Owner)
    ├─ Only tenant-scoped permissions
    └─ Can assign permissions to:
        ├─ BRANCH_ADMIN
        ├─ Doctors, Receptionists, Nurses, etc. (any user in tenant)

BRANCH_ADMIN (Branch Manager)
    ├─ Branch-scoped permissions (assigned by TENANT_ADMIN)
    └─ Can manage staff in their branch

DEPARTMENT_STAFF (Doctor, Receptionist, Nurse, Patient)
    ├─ Department-scoped permissions (assigned by TENANT_ADMIN or BRANCH_ADMIN)
    └─ No permission assignment rights
```

---

## 3. Database Schema (Prisma Models)

### 3.1 Admin Model (SUPER_ADMIN, SUB_ADMIN only)

```prisma
model admin {
  id       String  @id @default(uuid()) @db.Uuid

  // Auth
  email           String  @unique @db.Citext
  password        String
  isEmailVerified Boolean @default(false)

  // Profile
  firstName    String?
  lastName     String?
  fullName     String?
  dob          DateTime?
  mobile       String?
  country      String?
  city         String?
  houseNumber  String?
  streetNumber String?
  postcode     String?
  profileImage String?

  // System
  role        AdminRole  // SUPER_ADMIN, SUB_ADMIN
  status      UserStatus @default(ACTIVE)

  // Audit
  lastLoginAt     DateTime?
  lastLoginIp     String?
  lastLoginDevice String?

  // Preferences
  isPushNotification  Boolean @default(true)
  isEmailNotification Boolean @default(true)

  deletedAt DateTime?

  createdAt DateTime @default(now())
  updatedAt DateTime @updatedAt

  // Relations
  sessions user_session[] @relation("AdminSessions")
  permissions admin_permission[] @relation("AdminPermissions")
  createdTenants tenant[] @relation("TenantCreatedByAdmin")
  createdSubscriptions tenant_subscription[] @relation("SubscriptionCreatedByAdmin")
  reviewedKycs user_kyc[] @relation("KYCReviewerAdmin")
  kycAuditLogs kyc_audit_logs[] @relation("KycAuditReviewerAdmin")
  permissionsGranted user_permission[] @relation("PermissionGrantedByAdmin")

  @@index([role])
  @@index([deletedAt])
  @@index([fullName])
  @@index([email])
}
```

---

### 3.2 User Model (TENANT_ADMIN, DOCTOR, RECEPTIONIST, NURSE, PATIENT, etc.)

```prisma
model user {
  id       String  @id @default(uuid()) @db.Uuid
  tenantId String? @db.Uuid

  // Auth
  email           String  @unique @db.Citext
  password        String
  isEmailVerified Boolean @default(false)

  // Profile
  firstName    String?
  lastName     String?
  fullName     String?
  dob          DateTime?
  mobile       String?
  country      String?
  city         String?
  houseNumber  String?
  streetNumber String?
  postcode     String?
  profileImage String?

  // System
  role        UserRole       // TENANT_ADMIN, DOCTOR, NURSE, RECEPTIONIST, etc.
  status      UserStatus @default(ACTIVE)

  // Audit
  lastLoginAt     DateTime?
  lastLoginIp     String?
  lastLoginDevice String?

  // Preferences
  isPushNotification  Boolean @default(true)
  isEmailNotification Boolean @default(true)

  deletedAt DateTime?

  createdAt DateTime @default(now())
  updatedAt DateTime @updatedAt

  // Relations
  tenant   tenant? @relation(fields: [tenantId], references: [id])
  sessions user_session[] @relation("UserSessions")
  permissions user_permission[] @relation("UserPermissions")
  fcmTokens user_fcm_token[] @relation("UserFcmTokens")
  kycRecord user_kyc? @relation("UserKyc")
  reviewedKycs user_kyc[] @relation("KYCReviewerUser")
  kycDocuments user_kyc_documents[] @relation("UserKycDocuments")
  kycAuditLogs kyc_audit_logs[] @relation("KycAuditReviewerUser")
  permissionsGranted user_permission[] @relation("PermissionGrantedByUser")

  @@index([tenantId])
  @@index([role])
  @@index([tenantId, role])
  @@index([deletedAt])
  @@index([fullName])
  @@index([email])
}
```

---

### 3.2 Users Table (Roles for Identity Only)

```sql
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL,                       -- SUPER_ADMIN, SUB_ADMIN, TENANT_ADMIN, BRANCH_ADMIN, DOCTOR, RECEPTIONIST, PATIENT, etc.

    -- Tenant Association
    tenant_id UUID,                                  -- NULL for platform admins (SUPER_ADMIN, SUB_ADMIN)
    branch_id UUID,                                  -- Optional: specific branch assignment

    -- Account Status
    active BOOLEAN DEFAULT TRUE,
    email_verified BOOLEAN DEFAULT FALSE,
    last_login_at TIMESTAMP,

    -- Audit
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    -- Constraints
    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE,

    -- Per-tenant unique email (platform admins have globally unique emails)
    UNIQUE (email, tenant_id)
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_tenant_id ON users(tenant_id);
CREATE INDEX idx_users_role ON users(role);
```

---

### 3.3 Permissions Table (Flat List)

```sql
CREATE TABLE permissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    key VARCHAR(100) UNIQUE NOT NULL,               -- e.g., 'users:read', 'patients:write'
    description TEXT,
    category VARCHAR(50),                            -- e.g., 'users', 'patients', 'appointments'
    is_platform BOOLEAN DEFAULT FALSE,               -- TRUE = platform-only, FALSE = tenant permission

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_permissions_key ON permissions(key);
CREATE INDEX idx_permissions_category ON permissions(category);
CREATE INDEX idx_permissions_is_platform ON permissions(is_platform);
```

**Sample Permissions:**
```
-- Platform Permissions (SUPER_ADMIN, SUB_ADMIN only)
tenants:create, tenants:read, tenants:write, tenants:delete
users:read (platform), users:write (platform), users:delete (platform)
reports:read, reports:write

-- Tenant Permissions (TENANT_ADMIN, BRANCH_ADMIN, staff)
users:read, users:write, users:delete (tenant-scoped)
patients:read, patients:write, patients:delete
appointments:read, appointments:write, appointments:delete
prescriptions:read, prescriptions:write
vitals:read, vitals:write
roles:read (in tenant context)
```

---

### 3.4 User Permissions Table (Direct Assignment)

```sql
CREATE TABLE user_permissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    permission_id UUID NOT NULL,
    granted_by UUID,                                 -- Which admin assigned this
    tenant_id UUID,                                  -- Denormalized: for validation & filtering

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (permission_id) REFERENCES permissions(id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE,
    UNIQUE (user_id, permission_id)
);

CREATE INDEX idx_user_permissions_user_id ON user_permissions(user_id);
CREATE INDEX idx_user_permissions_tenant_id ON user_permissions(tenant_id);
```

---

### 3.5 Sessions Table (Production-Grade, Multi-Device)

```sql
CREATE TABLE user_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    tenant_id UUID,                                  -- Denormalized for query speed

    -- Device Identification (Production-Grade)
    device_name VARCHAR(255),                        -- e.g., 'Chrome on Windows', 'Safari on iOS'
    device_type VARCHAR(50) NOT NULL,                -- WEB, MOBILE, TABLET, API
    device_os VARCHAR(100),                          -- iOS, Android, Windows, macOS, Linux
    device_ip VARCHAR(45),                           -- IPv4 or IPv6

    -- Token Tracking
    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
    access_token_issued_at TIMESTAMP NOT NULL,
    refresh_token_expires_at TIMESTAMP NOT NULL,
    last_token_rotation_at TIMESTAMP,                -- Track token rotation for rotation policies

    -- Session Status & Activity
    active BOOLEAN DEFAULT TRUE,
    revoked_at TIMESTAMP,
    revoked_reason VARCHAR(100),                     -- 'user_logout', 'device_limit_exceeded', 'security_concern', etc.
    last_activity_at TIMESTAMP NOT NULL,
    last_activity_action VARCHAR(100),               -- 'login', 'api_call', 'token_refresh', etc.


    -- Device Metadata
    is_trusted BOOLEAN DEFAULT FALSE,                -- User marked this device as trusted
    is_suspicious BOOLEAN DEFAULT FALSE,             -- Anomaly detection flag
    security_risk_level VARCHAR(20) DEFAULT 'LOW',   -- LOW, MEDIUM, HIGH

    -- Audit
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE
);

CREATE INDEX idx_sessions_user_id ON user_sessions(user_id);
CREATE INDEX idx_sessions_user_active ON user_sessions(user_id, active);
CREATE INDEX idx_sessions_user_active_desc ON user_sessions(user_id, active, last_activity_at DESC);
CREATE INDEX idx_sessions_refresh_token_hash ON user_sessions(refresh_token_hash);
CREATE INDEX idx_sessions_device_fingerprint ON user_sessions(user_id, device_fingerprint);
CREATE INDEX idx_sessions_expires ON user_sessions(refresh_token_expires_at);
CREATE INDEX idx_sessions_is_suspicious ON user_sessions(user_id, is_suspicious);
```

---

### 3.6 User FCM Tokens Table (Push Notifications)

```sql
CREATE TABLE user_fcm_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    session_id UUID,                                 -- Link to device session
    tenant_id UUID,                                  -- Denormalized

    -- FCM Token Info
    fcm_token TEXT NOT NULL UNIQUE,                  -- Firebase Cloud Messaging token
    device_type VARCHAR(50) NOT NULL,                -- WEB, MOBILE, TABLET
    os VARCHAR(100),                                 -- iOS, Android, Web

    -- Token Status
    active BOOLEAN DEFAULT TRUE,
    last_used_at TIMESTAMP,
    expires_at TIMESTAMP,                            -- FCM tokens can expire

    -- Audit
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    FOREIGN KEY (session_id) REFERENCES user_sessions(id) ON DELETE SET NULL,
    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE
);

CREATE INDEX idx_fcm_tokens_user_id ON user_fcm_tokens(user_id);
CREATE INDEX idx_fcm_tokens_session_id ON user_fcm_tokens(session_id);
CREATE INDEX idx_fcm_tokens_token ON user_fcm_tokens(fcm_token);
CREATE INDEX idx_fcm_tokens_active ON user_fcm_tokens(user_id, active);
```

---

### 3.7 Device Limit Policy Table

```sql
CREATE TABLE device_limit_policies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID,                                  -- NULL = platform-wide policy
    max_devices_per_user INT NOT NULL,               -- e.g., 3, 5, 10
    enforcement_strategy VARCHAR(50) NOT NULL,      -- 'REJECT', 'AUTO_LOGOUT_OLDEST', 'PROMPT_USER'
    idle_timeout_minutes INT DEFAULT 30,
    absolute_timeout_hours INT DEFAULT 24,

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE
);

INSERT INTO device_limit_policies (tenant_id, max_devices_per_user, enforcement_strategy, idle_timeout_minutes, absolute_timeout_hours)
VALUES (NULL, 3, 'AUTO_LOGOUT_OLDEST', 30, 24);
-- Platform default: max 3 devices per user, auto-logout oldest device on 4th login
```

---

### 3.8 Subscription Plans Table

```sql
CREATE TABLE subscription_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL UNIQUE,              -- FREE, BASIC, PROFESSIONAL, ENTERPRISE
    description TEXT,
    billing_cycle VARCHAR(20) NOT NULL,             -- MONTHLY, YEARLY
    price DECIMAL(10, 2) NOT NULL,                  -- Price in currency (USD/INR etc)
    currency VARCHAR(10) DEFAULT 'USD',

    -- Feature Limits
    max_users INT,                                  -- Max users in tenant (NULL = unlimited)
    max_patients INT,                               -- Max patient records (NULL = unlimited)
    max_appointments_per_month INT,
    max_storage_gb INT,

    -- Status
    active BOOLEAN DEFAULT TRUE,
    deprecated_at TIMESTAMP,                        -- When plan was deprecated (for existing customers)

    -- Metadata
    stripe_price_id VARCHAR(255),                   -- Stripe Price ID for payments

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Sample Plans
INSERT INTO subscription_plans (name, description, billing_cycle, price, max_users, max_patients, max_appointments_per_month, max_storage_gb, stripe_price_id) VALUES
('FREE', 'Free tier - limited features', 'MONTHLY', 0, 5, 100, 100, 5, 'price_free'),
('BASIC', 'Small clinic', 'MONTHLY', 99, 10, 1000, 1000, 50, 'price_basic_monthly'),
('PROFESSIONAL', 'Medium hospital', 'MONTHLY', 499, 50, 10000, 10000, 500, 'price_professional_monthly'),
('ENTERPRISE', 'Large hospital chain', 'MONTHLY', 2000, NULL, NULL, NULL, NULL, 'price_enterprise_monthly');
```

---

### 3.9 Tenant Subscriptions Table

```sql
CREATE TABLE tenant_subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL UNIQUE,
    plan_id UUID NOT NULL,

    -- Billing Info
    billing_email VARCHAR(255),
    billing_address TEXT,

    -- Status
    status VARCHAR(50) NOT NULL,                    -- ACTIVE, TRIAL, SUSPENDED, CANCELLED, PAST_DUE
    trial_ends_at TIMESTAMP,                        -- NULL if not in trial
    started_at TIMESTAMP NOT NULL,
    ends_at TIMESTAMP,                              -- NULL if active/ongoing

    -- Renewal
    auto_renew BOOLEAN DEFAULT TRUE,
    renewal_at TIMESTAMP,                           -- Next billing date

    -- Payment Info
    stripe_subscription_id VARCHAR(255),
    stripe_customer_id VARCHAR(255),
    payment_method VARCHAR(50),                     -- CARD, BANK_TRANSFER, NET_TERMS

    -- Usage Tracking
    current_user_count INT DEFAULT 0,               -- For enforcement
    current_patient_count INT DEFAULT 0,
    current_storage_used_gb INT DEFAULT 0,

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE,
    FOREIGN KEY (plan_id) REFERENCES subscription_plans(id)
);

CREATE INDEX idx_subscriptions_tenant_id ON tenant_subscriptions(tenant_id);
CREATE INDEX idx_subscriptions_status ON tenant_subscriptions(status);
CREATE INDEX idx_subscriptions_renewal ON tenant_subscriptions(renewal_at);
```

---

### 3.10 Subscription Feature Access Table

```sql
CREATE TABLE subscription_features (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    plan_id UUID NOT NULL,
    feature_key VARCHAR(100) NOT NULL,              -- e.g., 'advanced_analytics', 'telemedicine', 'api_access'
    enabled BOOLEAN DEFAULT TRUE,
    limit_value VARCHAR(255),                       -- e.g., '100_records_per_month', 'unlimited'

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (plan_id) REFERENCES subscription_plans(id) ON DELETE CASCADE,
    UNIQUE (plan_id, feature_key)
);

-- Examples
INSERT INTO subscription_features (plan_id, feature_key, enabled, limit_value) VALUES
((SELECT id FROM subscription_plans WHERE name = 'FREE'), 'basic_appointments', TRUE, NULL),
((SELECT id FROM subscription_plans WHERE name = 'FREE'), 'advanced_analytics', FALSE, NULL),
((SELECT id FROM subscription_plans WHERE name = 'PROFESSIONAL'), 'telemedicine', TRUE, NULL),
((SELECT id FROM subscription_plans WHERE name = 'PROFESSIONAL'), 'advanced_analytics', TRUE, '12_months_history'),
((SELECT id FROM subscription_plans WHERE name = 'PROFESSIONAL'), 'api_access', TRUE, NULL);
```

---

### 3.11 Invoices/Billing Table

```sql
CREATE TABLE subscription_invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    subscription_id UUID NOT NULL,

    -- Invoice Details
    invoice_number VARCHAR(50) UNIQUE,              -- e.g., INV-2026-001234
    invoice_date DATE NOT NULL,
    due_date DATE NOT NULL,
    paid_date DATE,

    -- Amount
    amount_due DECIMAL(10, 2) NOT NULL,
    amount_paid DECIMAL(10, 2) DEFAULT 0,
    currency VARCHAR(10) DEFAULT 'USD',

    -- Status
    status VARCHAR(50) NOT NULL,                    -- DRAFT, SENT, PARTIAL, PAID, OVERDUE, CANCELLED

    -- Payment Details
    payment_method VARCHAR(50),
    stripe_invoice_id VARCHAR(255),
    payment_url TEXT,                               -- Link to pay (Stripe, etc.)

    -- Metadata
    billing_period_start DATE,
    billing_period_end DATE,
    notes TEXT,

    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (tenant_id) REFERENCES tenants(id) ON DELETE CASCADE,
    FOREIGN KEY (subscription_id) REFERENCES tenant_subscriptions(id)
);

CREATE INDEX idx_invoices_tenant_id ON subscription_invoices(tenant_id);
CREATE INDEX idx_invoices_status ON subscription_invoices(status);
CREATE INDEX idx_invoices_due_date ON subscription_invoices(due_date);
```

---

## 4. JWT Token Design

### 4.1 Access Token (15 minutes)

```json
{
  "sub": "usr_6ba7b810-9dad-11d1-80b4-00c04fd430c8",
  "email": "admin@apollo.com",
  "full_name": "Dr. Rajesh Kumar",
  "role": "TENANT_ADMIN",
  "tenant_id": "tnt_550e8400-e29b-41d4-a716-446655440000",
  "permissions": [
    "users:read",
    "users:write",
    "patients:read",
    "patients:write",
    "appointments:read",
    "appointments:write"
  ],
  "is_super_admin": false,
  "iss": "auth-service",
  "aud": "api-gateway",
  "iat": 1711612345,
  "exp": 1711613245,
  "jti": "sess_ffffffff-ffff-ffff-ffff-ffffffffffff"
}
```

**Key Claims:**
- `sub` — User ID
- `role` — User's role (identity/categorization)
- `tenant_id` — NULL if SUPER_ADMIN/SUB_ADMIN; set for tenant users
- `permissions` — Flattened array of permission keys (empty = implicit all if SUPER_ADMIN)
- `is_super_admin` — TRUE only if user is SUPER_ADMIN (instant permission bypass)
- `jti` — Session ID (for session validation)

---

### 4.2 SUPER_ADMIN Token Example

```json
{
  "sub": "usr_aaaabbbb-cccc-dddd-eeee-ffff00001234",
  "email": "super@platform.com",
  "full_name": "Super Admin",
  "role": "SUPER_ADMIN",
  "tenant_id": null,
  "permissions": [],                    -- EMPTY = implicit all permissions
  "is_super_admin": true,
  "iss": "auth-service",
  "aud": "api-gateway",
  "iat": 1711612345,
  "exp": 1711613245,
  "jti": "sess_ffffffff-ffff-ffff-ffff-ffffffffffff"
}
```

---

### 4.3 SUB_ADMIN Token Example

```json
{
  "sub": "usr_bbbbcccc-dddd-eeee-ffff-000000000000",
  "email": "subadmin@platform.com",
  "full_name": "Sub Admin",
  "role": "SUB_ADMIN",
  "tenant_id": null,
  "permissions": [
    "tenants:read",
    "tenants:write",
    "users:read",
    "users:write"
  ],
  "is_super_admin": false,
  "iss": "auth-service",
  "aud": "api-gateway",
  "iat": 1711612345,
  "exp": 1711613245,
  "jti": "sess_ffffffff-ffff-ffff-ffff-ffffffffffff"
}
```

---

### 4.4 Tenant User Token Example (Doctor)

```json
{
  "sub": "usr_ddddeeee-ffff-0000-1111-222222222222",
  "email": "doctor@apollo.com",
  "full_name": "Dr. Priya Sharma",
  "role": "DOCTOR",
  "tenant_id": "tnt_550e8400-e29b-41d4-a716-446655440000",
  "permissions": [
    "patients:read",
    "appointments:read",
    "prescriptions:write",
    "vitals:read"
  ],
  "is_super_admin": false,
  "iss": "auth-service",
  "aud": "api-gateway",
  "iat": 1711612345,
  "exp": 1711613245,
  "jti": "sess_ffffffff-ffff-ffff-ffff-ffffffffffff"
}
```

---

## 5. Permission Assignment Rules

### 5.1 SUPER_ADMIN

```
Rule: Empty permissions list = implicit all permissions
```

- No explicit permission assignment needed
- `permissions: []` in JWT
- Gateway logic: `if (is_super_admin) → grant_access()`
- Can assign permissions to SUB_ADMIN and TENANT_ADMIN

---

### 5.2 SUB_ADMIN

```
Rule: Explicit permissions only (assigned by SUPER_ADMIN)
```

**API: Assign permissions to SUB_ADMIN**
```
POST /api/v1/admin/users/{user_id}/permissions
Authorization: Bearer {super_admin_token}
{
  "permissions": ["tenants:read", "tenants:write", "users:read"]
}
```

- Only assigned permissions in JWT
- Cannot have implicit all
- Can also assign permissions to other SUB_ADMINs and TENANT_ADMINs

---

### 5.3 TENANT_ADMIN

```
Rule: Explicit permissions within tenant scope (assigned by SUPER_ADMIN or SUB_ADMIN)
```

**API: Assign permissions to TENANT_ADMIN**
```
POST /api/v1/admin/users/{user_id}/permissions
Authorization: Bearer {super_admin_token}
{
  "tenant_id": "tnt_550e8400-...",
  "permissions": ["users:read", "users:write", "patients:read", "patients:write", "appointments:read", "appointments:write"]
}
```

- Scoped to their tenant only (tenant_id in JWT)
- Can assign permissions to BRANCH_ADMIN and other tenant staff

**API: TENANT_ADMIN assigns permissions to staff**
```
POST /api/v1/users/{user_id}/permissions
Authorization: Bearer {tenant_admin_token}
{
  "permissions": ["patients:read", "appointments:create"]
}
```

---

### 5.4 BRANCH_ADMIN & Department Staff

```
Rule: Explicit permissions within tenant scope (assigned by TENANT_ADMIN)
```

- Assigned by TENANT_ADMIN only
- Scoped to tenant
- No permission assignment rights
- Examples:
  - DOCTOR: `patients:read, appointments:read, prescriptions:write, vitals:read`
  - RECEPTIONIST: `patients:write, appointments:create, users:read`
  - NURSE: `patients:read, vitals:write`
  - PATIENT: `profile:read, appointments:read, appointments:create`

---

## 6. Device Limit Enforcement (Max 3 Devices)

### 6.1 Check Device Limit on Login

```
1. User attempts login

2. Auth Service checks:
   a) Query active sessions count for user:
      SELECT COUNT(*) FROM user_sessions
      WHERE user_id = $1 AND active = true

   b) Query device limit policy:
      SELECT max_devices_per_user, enforcement_strategy
      FROM device_limit_policies
      WHERE tenant_id = $2 OR tenant_id IS NULL
      ORDER BY tenant_id NULLS LAST
      LIMIT 1

   c) If active_sessions >= max_devices:
      - Apply enforcement_strategy:

      STRATEGY 1: REJECT
        → Deny login with 403 response
        → Message: "Max 3 devices exceeded. Logout from another device."

      STRATEGY 2: AUTO_LOGOUT_OLDEST (Recommended)
        → Find oldest inactive session (ordered by last_activity_at ASC)
        → Revoke it automatically
        → Proceed with new login
        → Send notification to user: "Logged out from {device_name}"

      STRATEGY 3: PROMPT_USER
        → Return 429 with list of active devices
        → Client must prompt user to select which device to logout
        → Re-attempt login with device_to_logout_id parameter
```

**Example: 4th Login with AUTO_LOGOUT_OLDEST**

```sql
-- Find oldest inactive session
SELECT id, device_name, last_activity_at
FROM user_sessions
WHERE user_id = $1 AND active = true
ORDER BY last_activity_at ASC
LIMIT 1;

-- Revoke oldest session
UPDATE user_sessions
SET active = false, revoked_at = now(), revoked_reason = 'device_limit_exceeded'
WHERE id = $oldest_session_id;

-- Create new session for new device
INSERT INTO user_sessions (...) VALUES (...);
```

### 6.2 Store FCM Token on Login

```
1. After successful login, client sends FCM token:

   POST /api/v1/auth/login
   {
     "email": "doctor@apollo.com",
     "password": "...",
     "device_name": "Chrome on Windows",
     "device_ip": "192.168.1.100",
     "fcm_token": "eNRrZF3...xyz",
     "device_type": "WEB",
     "device_os": "Windows",
     "device_browser": "Chrome"
   }

2. Auth Service:
   a) Create user_sessions entry (as before)
   b) Create user_fcm_tokens entry:
      INSERT INTO user_fcm_tokens (user_id, session_id, fcm_token, device_type, os, active)
      VALUES ($user_id, $session_id, $fcm_token, 'WEB', 'Windows', true)

   c) Mark old FCM tokens for this device as inactive (same device_fingerprint):
      UPDATE user_fcm_tokens
      SET active = false
      WHERE user_id = $1 AND device_type = 'WEB' AND session_id != $new_session_id

3. Return access token + refresh token (as normal)
```

### 6.3 Update FCM Token on Token Refresh

```
1. Token refresh happens

2. Auth Service:
   a) Validate old FCM token still works
   b) If old FCM token expired → client sends new token in refresh request:
      POST /api/v1/auth/refresh
      {
        "refresh_token": "...",
        "fcm_token": "new_eNRrZF3...xyz"
      }

   c) Update user_fcm_tokens:
      UPDATE user_fcm_tokens
      SET fcm_token = $new_token, last_used_at = now()
      WHERE session_id = $session_id
```

### 6.4 Use FCM Tokens for Notifications

```
Example: Send notification to user on all active devices

SELECT u.id, ufct.fcm_token, ufct.device_type
FROM users u
JOIN user_fcm_tokens ufct ON u.id = ufct.user_id
WHERE u.id = $1 AND ufct.active = true;

-- Send push notification to each fcm_token via Firebase Cloud Messaging
-- notification-service calls Firebase Admin SDK
```

### 6.5 Clean Up Expired FCM Tokens

```sql
-- Scheduled job (daily):
DELETE FROM user_fcm_tokens
WHERE expires_at < now() OR (last_used_at < now() - interval '90 days');
```

---

## 7. Subscription & Tenant Limits

### 7.1 Check Subscription on Login

```
1. User logs in

2. Auth Service queries:
   SELECT s.status, p.max_users, p.max_patients, s.current_user_count
   FROM tenant_subscriptions s
   JOIN subscription_plans p ON s.plan_id = p.id
   WHERE s.tenant_id = $tenant_id;

3. Check subscription status:
   - ACTIVE → Proceed ✅
   - TRIAL → Proceed (but track trial end date) ✅
   - SUSPENDED → Reject login with 403, message: "Subscription suspended. Contact support."
   - PAST_DUE → Proceed but warn: "Payment overdue. Update payment method."
   - CANCELLED → Reject login with 403, message: "Subscription cancelled."

4. Optional: Check user limit:
   IF current_user_count >= max_users:
     → Deny new user creation
     → Allow existing users to login
```

### 7.2 Add Subscription Info to JWT

```json
{
  "sub": "usr_6ba7b810-...",
  "tenant_id": "tnt_550e8400-...",
  "role": "TENANT_ADMIN",
  "permissions": ["users:read", "users:write", ...],
  "subscription": {
    "plan": "PROFESSIONAL",
    "status": "ACTIVE",
    "max_users": 50,
    "current_users": 28,
    "expires_at": "2027-03-29T00:00:00Z",
    "trial_ends_at": null,
    "features": ["telemedicine", "advanced_analytics", "api_access"]
  }
}
```

### 7.3 Feature Access Check

```java
// In API Gateway or Service:
if (!token.subscription.features.contains("telemedicine")) {
  return 403 Forbidden("Feature not available on your plan");
}
```

---

## 8. Authentication & Permission Flow

### 8.1 Login Flow (Updated with Device Limit & FCM)

```
1. Client sends POST /api/v1/auth/login
   {
     "email": "admin@apollo.com",
     "password": "secure-password",
     "device_name": "Chrome on Windows",
     "device_ip": "192.168.1.100",
     "device_type": "WEB",
     "device_browser": "Chrome",
     "device_os": "Windows",
     "user_agent": "Mozilla/5.0...",
     "fcm_token": "eNRrZF3...xyz"
   }

2. Auth Service:
   a) Query user by email
   b) Validate password
   c) Check if user.active == true
   d) Load user permissions
   e) Check tenant subscription status:
      - If SUSPENDED/CANCELLED → Reject login with 403
      - If PAST_DUE → Proceed with warning in response
   f) **NEW: Check device limit**:
      - Get active session count for user
      - If >= max_devices AND enforcement_strategy == AUTO_LOGOUT_OLDEST:
        → Revoke oldest device
      - If >= max_devices AND enforcement_strategy == REJECT:
        → Return 403 with device limit error
   g) Create user_sessions record with:
      - device_fingerprint (hash of IP + User-Agent + device info)
      - device_type, device_os, device_browser
      - device_ua_hash
      - idle_timeout_seconds, absolute_timeout_seconds
      - is_suspicious = false (initially)
   h) **NEW: Create FCM token entry**:
      INSERT INTO user_fcm_tokens (user_id, session_id, fcm_token, device_type, os, active)
   i) Generate access token with:
      - user.role, user.tenant_id
      - All permissions
      - is_super_admin flag
      - subscription info (plan, features, limits)
   j) Generate refresh token (opaque) + hash it
   k) Return tokens

3. Response:
   {
     "access_token": "eyJhbGc...",
     "refresh_token": "opaque-random-string",
     "expires_in": 900,
     "user": {
       "id": "usr_6ba7b810-...",
       "email": "admin@apollo.com",
       "full_name": "Dr. Rajesh Kumar",
       "role": "TENANT_ADMIN",
       "tenant_id": "tnt_550e8400-..."
     },
     "subscription": {
       "plan": "PROFESSIONAL",
       "status": "ACTIVE",
       "max_users": 50,
       "expires_at": "2027-03-29T00:00:00Z"
     },
     "devices": {
       "current_device": {
         "session_id": "sess_ffffffff-...",
         "device_name": "Chrome on Windows",
         "created_at": "2026-03-29T10:00:00Z"
       },
       "active_devices": 2,
       "max_devices": 3
     }
   }
```

---

### 6.2 Permission Check at API Gateway

```
1. API Gateway receives request with Authorization header

2. Validate JWT:
   - Check signature
   - Check expiration
   - Validate session (call auth-service or cache)

3. Permission check for action (e.g., GET /api/v1/users):

   if (token.is_super_admin == true) {
     → Allow (implicit all permissions)
   } else if (token.permissions.contains("users:read")) {
     → Allow
   } else {
     → Deny (403 Forbidden)
   }

4. Tenant isolation:
   - If action requires tenant_id, verify token.tenant_id matches request tenant_id
   - Platform admins (tenant_id == null) can access any tenant
```

---

### 6.3 Token Refresh Flow

```
1. Client sends POST /api/v1/auth/refresh
   { "refresh_token": "opaque-string" }

2. Auth Service:
   a) Hash refresh_token
   b) Find session by refresh_token_hash
   c) Verify session active & not expired
   d) Reload user permissions (in case they changed)
   e) Generate new access token
   f) Optionally rotate refresh token

3. Response: New access token (+ new refresh token if rotated)
```

---

### 6.4 Logout Flow

```
1. Client sends POST /api/v1/auth/logout
   Authorization: Bearer {access_token}

2. Auth Service:
   a) Validate access token
   b) Extract session_id (jti claim)
   c) Mark session as revoked:
      UPDATE user_sessions
      SET active = false, revoked_at = now
      WHERE id = jti
```

---

## 7. Permission Assignment APIs

### 7.1 SUPER_ADMIN Assigns Permissions to SUB_ADMIN

```
POST /api/v1/admin/users/{user_id}/permissions
Authorization: Bearer {super_admin_token}

{
  "permissions": ["tenants:read", "tenants:write", "users:read", "users:write"]
}

Response:
{
  "user_id": "usr_bbbbcccc-...",
  "permissions": ["tenants:read", "tenants:write", "users:read", "users:write"]
}
```

---

### 7.2 SUPER_ADMIN Assigns Permissions to TENANT_ADMIN

```
POST /api/v1/admin/users/{user_id}/permissions
Authorization: Bearer {super_admin_token}

{
  "tenant_id": "tnt_550e8400-...",
  "permissions": ["users:read", "users:write", "patients:read", "patients:write", "appointments:read"]
}
```

---

### 7.3 TENANT_ADMIN Assigns Permissions to Staff

```
POST /api/v1/users/{user_id}/permissions
Authorization: Bearer {tenant_admin_token}

{
  "permissions": ["patients:read", "appointments:create"]
}
```

---

### 7.4 Get Available Permissions

```
GET /api/v1/permissions
Authorization: Bearer {any_token}

Response:
[
  {
    "id": "perm_aaaabbbb-...",
    "key": "users:read",
    "description": "Read users",
    "category": "users",
    "is_platform": false
  },
  ...
]
```

---

### 7.5 Remove Permission from User

```
DELETE /api/v1/users/{user_id}/permissions/{permission_id}
Authorization: Bearer {admin_token}

Response: 204 No Content
```

---

## 8. Multi-Device Session Management

### 8.1 Get Active Sessions

```
GET /api/v1/auth/sessions
Authorization: Bearer {access_token}

Response:
[
  {
    "session_id": "sess_ffffffff-...",
    "device_name": "Chrome on Windows",
    "device_ip": "192.168.1.100",
    "last_activity_at": "2026-03-28T10:30:00Z",
    "active": true
  },
  {
    "session_id": "sess_eeeeeeee-...",
    "device_name": "Safari on iPhone",
    "device_ip": "203.0.113.45",
    "last_activity_at": "2026-03-28T08:15:00Z",
    "active": true
  }
]
```

---

### 8.2 Revoke Specific Device

```
DELETE /api/v1/auth/sessions/{session_id}
Authorization: Bearer {access_token}

Effect: User logged out from that device only
```

---

### 8.3 Logout All Devices

```
POST /api/v1/auth/logout-all-devices
Authorization: Bearer {access_token}

Effect: All active sessions revoked
```

---

## 9. Tenant Onboarding Flow

```
1. SUPER_ADMIN creates tenant:
   POST /api/v1/tenants
   {
     "name": "Apollo Hospitals Bangalore",
     "slug": "apollo-bangalore",
     "email": "support@apollo.com"
   }
   → Returns tenant_id

2. SUPER_ADMIN creates TENANT_ADMIN user:
   POST /api/v1/users
   {
     "email": "admin@apollo.com",
     "password": "...",
     "full_name": "Apollo Admin",
     "role": "TENANT_ADMIN",
     "tenant_id": "tnt_550e8400-..."
   }

3. SUPER_ADMIN assigns permissions to TENANT_ADMIN:
   POST /api/v1/admin/users/{tenant_admin_user_id}/permissions
   {
     "tenant_id": "tnt_550e8400-...",
     "permissions": [
       "users:read", "users:write",
       "patients:read", "patients:write",
       "appointments:read", "appointments:write",
       "prescriptions:read"
     ]
   }

4. TENANT_ADMIN logs in and can now:
   - Create staff users (DOCTOR, RECEPTIONIST, NURSE, etc.)
   - Assign permissions to staff
   - Manage patients
   - Create BRANCH_ADMIN users
   - Assign permissions to BRANCH_ADMIN
```

---

## 10. Implementation Roadmap

### Phase 1: Core Infrastructure (Week 1)
- [ ] Create tenants, users, permissions, user_permissions tables
- [ ] Implement login endpoint (POST /api/v1/auth/login)
- [ ] Generate JWT with user permissions
- [ ] Implement token validation

### Phase 2: Permission Assignment (Week 2)
- [ ] Implement assign-permissions endpoint
- [ ] SUPER_ADMIN assigns to SUB_ADMIN
- [ ] SUPER_ADMIN assigns to TENANT_ADMIN
- [ ] TENANT_ADMIN assigns to staff
- [ ] Implement is_super_admin flag in JWT

### Phase 3: Permission Checks (Week 3)
- [ ] Implement permission validation at API Gateway
- [ ] Implement SUPER_ADMIN bypass (is_super_admin=true)
- [ ] Implement tenant isolation checks
- [ ] Implement remove-permission endpoint

### Phase 4: Multi-Device & Sessions (Week 4)
- [ ] Implement token refresh endpoint
- [ ] Track device info in user_sessions
- [ ] Implement get-sessions endpoint
- [ ] Implement logout-all-devices endpoint
- [ ] Implement revoke-single-device endpoint

### Phase 5: Tenant Onboarding (Week 5)
- [ ] Implement tenant creation endpoint
- [ ] Implement TENANT_ADMIN user creation
- [ ] Assign initial permissions to TENANT_ADMIN
- [ ] Test full onboarding flow

### Phase 6: Staff Management (Week 6)
- [ ] Implement staff user creation
- [ ] Implement permission assignment by TENANT_ADMIN
- [ ] Implement BRANCH_ADMIN workflows
- [ ] Patient registration

### Phase 7: Security Hardening (Week 7)
- [ ] Rate limiting on login/refresh
- [ ] Brute force detection
- [ ] Session cleanup job (delete revoked > 90 days)
- [ ] Email verification flow
- [ ] Audit logging for permission changes
- [ ] Token rotation policy

---

## 11. API Endpoints Summary

### Auth & Sessions

| Endpoint | Method | Auth | Purpose |
|----------|--------|------|---------|
| `/api/v1/auth/login` | POST | Public | Login with email + password + FCM token |
| `/api/v1/auth/refresh` | POST | Public | Refresh access token (with optional FCM token update) |
| `/api/v1/auth/logout` | POST | User | Logout current device |
| `/api/v1/auth/logout-all-devices` | POST | User | Logout all devices |
| `/api/v1/auth/sessions` | GET | User | List active sessions (with device limit info) |
| `/api/v1/auth/sessions/{session_id}` | DELETE | User | Revoke specific device |
| `/api/v1/auth/fcm-token` | POST | User | Update FCM token for current session |

### Users & Permissions

| Endpoint | Method | Auth | Purpose |
|----------|--------|------|---------|
| `/api/v1/users` | POST | SUPER_ADMIN/TENANT_ADMIN | Create user |
| `/api/v1/users/{user_id}/permissions` | POST | TENANT_ADMIN | Assign permissions |
| `/api/v1/users/{user_id}/permissions/{perm_id}` | DELETE | TENANT_ADMIN | Remove permission |
| `/api/v1/admin/users/{user_id}/permissions` | POST | SUPER_ADMIN/SUB_ADMIN | Assign platform permissions |
| `/api/v1/permissions` | GET | Authenticated | List available permissions |

### Subscription & Billing

| Endpoint | Method | Auth | Purpose |
|----------|--------|------|---------|
| `/api/v1/subscription-plans` | GET | Public | List available plans |
| `/api/v1/tenants/{tenant_id}/subscription` | GET | TENANT_ADMIN | Get current subscription |
| `/api/v1/tenants/{tenant_id}/subscription` | POST | SUPER_ADMIN | Create/change subscription |
| `/api/v1/tenants/{tenant_id}/subscription/upgrade` | POST | SUPER_ADMIN | Upgrade subscription |
| `/api/v1/tenants/{tenant_id}/subscription/cancel` | POST | SUPER_ADMIN | Cancel subscription |
| `/api/v1/tenants/{tenant_id}/invoices` | GET | TENANT_ADMIN | Get invoices |
| `/api/v1/subscription/features` | GET | Authenticated | Get available features for user's plan |

### Device & Tenant Management

| Endpoint | Method | Auth | Purpose |
|----------|--------|------|---------|
| `/api/v1/tenants` | POST | SUPER_ADMIN | Create tenant |
| `/api/v1/tenants/{tenant_id}/device-limit` | GET | SUPER_ADMIN | Get device limit policy |
| `/api/v1/tenants/{tenant_id}/device-limit` | POST | SUPER_ADMIN | Set device limit policy |

---

## 12. Query Examples

### Get all permissions for a user

```sql
SELECT p.id, p.key, p.description
FROM permissions p
JOIN user_permissions up ON p.id = up.permission_id
WHERE up.user_id = $1;
```

### Get all users in a tenant with their permissions

```sql
SELECT
    u.id, u.email, u.full_name, u.role,
    ARRAY_AGG(p.key) AS permissions
FROM users u
LEFT JOIN user_permissions up ON u.id = up.user_id
LEFT JOIN permissions p ON up.permission_id = p.id
WHERE u.tenant_id = $1
GROUP BY u.id;
```

### Get staff with specific permission in tenant

```sql
SELECT DISTINCT u.id, u.email, u.full_name, u.role
FROM users u
JOIN user_permissions up ON u.id = up.user_id
JOIN permissions p ON up.permission_id = p.id
WHERE u.tenant_id = $1 AND p.key = $2;
```

---

## 12. Notification & FCM Token Flow

### Sending Notifications to User on All Devices

```java
// In notification-service

1. Event triggered (e.g., appointment scheduled)

2. Query all active FCM tokens for user:
   SELECT fcm_token, device_type, session_id
   FROM user_fcm_tokens
   WHERE user_id = $1 AND active = true;

3. Send notification via Firebase Cloud Messaging:
   FOR EACH fcm_token:
     firebaseMessaging.send(
       Message.builder()
         .setToken(fcm_token)
         .setNotification(Notification.builder()
           .setTitle("Appointment Scheduled")
           .setBody("Your appointment is confirmed")
           .build())
         .putData("appointment_id", appointment_id)
         .build()
     );

4. Handle FCM errors:
   - If error = "InvalidRegistrationToken" → Mark token as inactive
   - If error = "MessageRateExceeded" → Retry with exponential backoff
   - If error = "Unavailable" → Retry with exponential backoff
```

### Cleanup Expired FCM Tokens (Background Job)

```
Schedule: Daily, 3 AM

1. Delete tokens older than 90 days without activity:
   DELETE FROM user_fcm_tokens
   WHERE last_used_at < NOW() - INTERVAL '90 days';

2. Delete tokens marked as inactive > 30 days:
   DELETE FROM user_fcm_tokens
   WHERE active = false AND updated_at < NOW() - INTERVAL '30 days';
```

---

## 13. Subscription Checks During Operations

### 7.1 Check User Limit on Create User

```java
// Before creating new user in TENANT_ADMIN's tenant:

1. Query subscription:
   SELECT p.max_users, s.current_user_count
   FROM tenant_subscriptions s
   JOIN subscription_plans p ON s.plan_id = p.id
   WHERE s.tenant_id = $tenant_id;

2. Check limit:
   IF p.max_users != NULL AND current_user_count >= p.max_users:
     REJECT creation with error: "User limit exceeded for your plan"

3. On success, increment:
   UPDATE tenant_subscriptions
   SET current_user_count = current_user_count + 1
   WHERE tenant_id = $tenant_id;
```

### 7.2 Check Patient Limit on Patient Registration

```java
// Before creating patient record:

1. Query subscription limits:
   SELECT p.max_patients, s.current_patient_count
   FROM tenant_subscriptions s
   JOIN subscription_plans p ON s.plan_id = p.id
   WHERE s.tenant_id = $tenant_id;

2. Check limit:
   IF p.max_patients != NULL AND current_patient_count >= p.max_patients:
     REJECT with error: "Patient limit exceeded for your plan"

3. On success, increment:
   UPDATE tenant_subscriptions
   SET current_patient_count = current_patient_count + 1
   WHERE tenant_id = $tenant_id;
```

### 7.3 Check Feature Access

```java
// Before allowing telemedicine appointment:

1. Extract from JWT token:
   String[] features = token.subscription.features;

2. Check:
   IF !Arrays.contains(features, "telemedicine"):
     REJECT with 403: "Feature not available on your plan"

3. Examples:
   - "advanced_analytics" → only on PROFESSIONAL+
   - "api_access" → only on PROFESSIONAL+
   - "custom_roles" → only on ENTERPRISE
   - "white_label" → only on ENTERPRISE
```

---

## 14. Testing Checklist

- [ ] SUPER_ADMIN token has is_super_admin = true, permissions = []
- [ ] SUB_ADMIN token has assigned permissions only
- [ ] TENANT_ADMIN can only see own tenant data
- [ ] TENANT_ADMIN can assign permissions to staff
- [ ] DOCTOR/RECEPTIONIST receive correct permissions in JWT
- [ ] Permission check denies unpermitted actions (403)
- [ ] is_super_admin bypass works correctly
- [ ] Email uniqueness enforced per tenant
- [ ] Multi-device sessions tracked separately
- [ ] Logout from one device doesn't affect others
- [ ] Token refresh updates permissions (if changed)
- [ ] Revoked refresh tokens rejected
- [ ] Platform admins can access any tenant
- [ ] Permission removal takes effect on next login

---

*Last updated: 2026-03-28*
