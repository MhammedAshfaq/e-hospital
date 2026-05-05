-- Migration: admin password history + generic admin audit log
-- Service:   auth-service
-- Created:   2026-04-03 12:00:00

-- Tracks when the password was last changed (self-service or future flows).
ALTER TABLE admins
  ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMPTZ NULL;

COMMENT ON COLUMN admins.password_changed_at IS 'UTC instant when password_hash was last updated';

-- Previous password hashes (BCrypt), retained for reuse detection (last N checked in application code).
CREATE TABLE IF NOT EXISTS admin_password_history (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  admin_id UUID NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  created_by UUID NOT NULL,
  change_reason VARCHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT fk_admin_password_history_admin
    FOREIGN KEY (admin_id) REFERENCES admins(id) ON DELETE CASCADE,
  CONSTRAINT fk_admin_password_history_created_by
    FOREIGN KEY (created_by) REFERENCES admins(id) ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_admin_password_history_admin_created
  ON admin_password_history (admin_id, created_at DESC);

COMMENT ON TABLE admin_password_history IS 'Historical BCrypt hashes per admin; never expose to clients';

-- Generic audit trail for admin actions (password, RBAC, profile, etc.).
CREATE TABLE IF NOT EXISTS admin_audit_logs (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  actor_admin_id UUID NOT NULL,
  target_admin_id UUID NOT NULL,
  action VARCHAR(100) NOT NULL,
  description VARCHAR(2000),
  ip_address VARCHAR(45),
  user_agent TEXT,
  metadata_json JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT fk_admin_audit_logs_actor
    FOREIGN KEY (actor_admin_id) REFERENCES admins(id) ON DELETE RESTRICT,
  CONSTRAINT fk_admin_audit_logs_target
    FOREIGN KEY (target_admin_id) REFERENCES admins(id) ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_actor_created
  ON admin_audit_logs (actor_admin_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_target_created
  ON admin_audit_logs (target_admin_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_admin_audit_logs_action
  ON admin_audit_logs (action);

COMMENT ON TABLE admin_audit_logs IS 'Append-only audit events for admin-originated actions';
