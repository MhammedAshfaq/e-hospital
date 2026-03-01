-- Migration: notification_table
-- Service:   notification-service
-- Created:   2026-02-22 12:57:16

CREATE TABLE IF NOT EXISTS notification_templates (
    id              BIGSERIAL       PRIMARY KEY,
    name            VARCHAR(100)    NOT NULL UNIQUE,
    channel         VARCHAR(20)     NOT NULL,
    subject         VARCHAR(255),
    body_template   TEXT            NOT NULL,
    is_active       BOOLEAN         NOT NULL DEFAULT TRUE,
    tenant_id       BIGINT,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS notification_logs (
    id              BIGSERIAL       PRIMARY KEY,
    template_id     BIGINT          REFERENCES notification_templates(id),
    channel         VARCHAR(20)     NOT NULL,
    recipient       VARCHAR(255)    NOT NULL,
    subject         VARCHAR(255),
    body            TEXT,
    status          VARCHAR(20)     NOT NULL DEFAULT 'PENDING',
    error_message   TEXT,
    tenant_id       BIGINT,
    branch_id       BIGINT,
    sent_at         TIMESTAMP,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS notification_preferences (
    id              BIGSERIAL       PRIMARY KEY,
    user_id         BIGINT          NOT NULL,
    channel         VARCHAR(20)     NOT NULL,
    is_enabled      BOOLEAN         NOT NULL DEFAULT TRUE,
    tenant_id       BIGINT,
    created_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP       NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, channel)
);

CREATE INDEX IF NOT EXISTS idx_notification_logs_tenant ON notification_logs(tenant_id);
CREATE INDEX IF NOT EXISTS idx_notification_logs_status ON notification_logs(status);
CREATE INDEX IF NOT EXISTS idx_notification_logs_recipient ON notification_logs(recipient);
CREATE INDEX IF NOT EXISTS idx_notification_logs_created ON notification_logs(created_at);
CREATE INDEX IF NOT EXISTS idx_notification_preferences_user ON notification_preferences(user_id);
