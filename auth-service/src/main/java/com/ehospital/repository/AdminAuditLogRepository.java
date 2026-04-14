package com.ehospital.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.AdminAuditLog;

/**
 * Append-only audit log for admin actions (password, RBAC, etc.).
 */
@Repository
public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, UUID> {
}
