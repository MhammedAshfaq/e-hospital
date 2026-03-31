-- Seed exactly one super admin account.
-- Default password hash below is for: password
-- Change password immediately after first login.

INSERT INTO admin (
  id,
  email,
  password_hash,
  is_email_verified,
  first_name,
  last_name,
  status,
  role,
  is_push_notification,
  is_email_notification
)
VALUES (
  '550e8400-e29b-41d4-a716-446655550001'::uuid,
  'super-admin@ehospital.com',
  '$2a$10$7EqJtq98hPqEX7fNZaFWoOhiD1CmvYzu3/n6PvJEa3TBUnIFVWMGK',
  TRUE,
  'Super',
  'Admin',
  'ACTIVE',
  'SUPER_ADMIN',
  TRUE,
  TRUE
)
ON CONFLICT (email) DO NOTHING;

-- Map super admin to PLATFORM_ADMIN role.
INSERT INTO admin_roles (admin_id, role_id, active)
SELECT
  a.id,
  r.id,
  TRUE
FROM admin a
JOIN roles r ON r.name = 'PLATFORM_ADMIN'
LEFT JOIN admin_roles ar
  ON ar.admin_id = a.id
 AND ar.role_id = r.id
WHERE a.email = 'super-admin@ehospital.com'
  AND ar.id IS NULL;
