package com.ehospital.domain.enums;

/**
 * Stored in {@code admin_password_history.change_reason}; extend as new flows write history rows.
 */
public enum PasswordChangeReason {

    /** Authenticated admin changed their own password. */
    SELF_SERVICE_PASSWORD_CHANGE
}
