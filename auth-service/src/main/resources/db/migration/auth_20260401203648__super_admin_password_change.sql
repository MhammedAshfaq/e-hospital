-- Migration: admin_password_changing
-- Service:   auth-service
-- Created:   2026-04-01 18:13:36


-- Write your SQL migration below


UPDATE admins
SET password_hash = '$2a$10$zXiu9nY1s1pP498Qtvi00uwAS5cZdTtJZa5nPVF9EukFkBQToTDtS'
WHERE email = 'super-admin@ehospital.com';

