package com.ehospital.domain.enums;

/**
 * Values for {@code admin_audit_logs.action}. Designed for many admin operations beyond password changes.
 */
public enum AdminAuditAction {

    PASSWORD_CHANGED_SELF_SERVICE,

    /** Target admin’s active roles were set to a single role (replaces prior assignments). */
    TARGET_ADMIN_ROLE_SET

    // Future: ROLE_REVOKED, PROFILE_UPDATED, ADMIN_SUSPENDED, ...
}
