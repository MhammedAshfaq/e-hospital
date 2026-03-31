-- Seed default roles and permissions for current auth domain.

-- ============================================================================
-- ROLES
-- ============================================================================
INSERT INTO roles (name, scope, description, active)
VALUES
  ('PLATFORM_ADMIN', 'PLATFORM', 'Platform owner with full access', TRUE),
  ('SUB_ADMIN', 'PLATFORM', 'Platform operations administrator', TRUE),
  ('COMPLIANCE_ADMIN', 'PLATFORM', 'Compliance and audit administrator', TRUE),
  ('SUPPORT_ADMIN', 'PLATFORM', 'Support and helpdesk administrator', TRUE)
ON CONFLICT (name) DO NOTHING;

-- ============================================================================
-- PERMISSIONS
-- ============================================================================
INSERT INTO permissions (code, description, scope)
VALUES
  -- Platform management
  ('admin:read', 'Read admin accounts', 'PLATFORM'),
  ('admin:write', 'Create and update admin accounts', 'PLATFORM'),
  ('admin:delete', 'Delete admin accounts', 'PLATFORM'),

  ('roles:read', 'Read roles', 'PLATFORM'),
  ('roles:write', 'Create and update roles', 'PLATFORM'),

  ('permissions:read', 'Read permissions', 'PLATFORM'),
  ('permissions:write', 'Create and update permissions', 'PLATFORM'),

  ('tenants:read', 'Read tenant data', 'PLATFORM'),
  ('tenants:write', 'Create and update tenants', 'PLATFORM'),
  ('tenants:delete', 'Delete tenants', 'PLATFORM'),

  ('subscriptions:read', 'Read subscription data', 'PLATFORM'),
  ('subscriptions:write', 'Create and update subscriptions', 'PLATFORM'),

  ('audit:read', 'Read audit logs', 'PLATFORM'),
  ('kyc:review', 'Review KYC records', 'PLATFORM'),

  -- Tenant scope (kept for future tenant-side auth expansion)
  ('users:read', 'Read tenant users', 'TENANT'),
  ('users:write', 'Create and update tenant users', 'TENANT'),
  ('patients:read', 'Read patient records', 'TENANT'),
  ('patients:write', 'Create and update patient records', 'TENANT'),
  ('appointments:read', 'Read appointments', 'TENANT'),
  ('appointments:write', 'Create and update appointments', 'TENANT')
ON CONFLICT (code) DO NOTHING;

-- ============================================================================
-- ROLE -> PERMISSION MAPPING
-- ============================================================================

-- PLATFORM_ADMIN: all permissions
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
LEFT JOIN role_permissions rp
  ON rp.role_id = r.id
 AND rp.permission_id = p.id
WHERE r.name = 'PLATFORM_ADMIN'
  AND rp.id IS NULL;

-- SUB_ADMIN: broad platform operations
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p
  ON p.code IN (
    'admin:read',
    'roles:read',
    'permissions:read',
    'tenants:read',
    'tenants:write',
    'subscriptions:read',
    'subscriptions:write',
    'kyc:review',
    'audit:read'
  )
LEFT JOIN role_permissions rp
  ON rp.role_id = r.id
 AND rp.permission_id = p.id
WHERE r.name = 'SUB_ADMIN'
  AND rp.id IS NULL;

-- COMPLIANCE_ADMIN: compliance-only capabilities
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p
  ON p.code IN (
    'kyc:review',
    'audit:read',
    'tenants:read',
    'users:read',
    'patients:read'
  )
LEFT JOIN role_permissions rp
  ON rp.role_id = r.id
 AND rp.permission_id = p.id
WHERE r.name = 'COMPLIANCE_ADMIN'
  AND rp.id IS NULL;

-- SUPPORT_ADMIN: support desk capabilities
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p
  ON p.code IN (
    'admin:read',
    'roles:read',
    'permissions:read',
    'tenants:read',
    'subscriptions:read',
    'users:read',
    'patients:read',
    'appointments:read'
  )
LEFT JOIN role_permissions rp
  ON rp.role_id = r.id
 AND rp.permission_id = p.id
WHERE r.name = 'SUPPORT_ADMIN'
  AND rp.id IS NULL;

