-- Migration: sessioTableRefreshTokenNameChange
-- Service:   auth-service
-- Created:   2026-04-02 22:42:54


-- Write your SQL migration below


ALTER TABLE sessions RENAME COLUMN refresh_token_hash TO refresh_token_jti;

