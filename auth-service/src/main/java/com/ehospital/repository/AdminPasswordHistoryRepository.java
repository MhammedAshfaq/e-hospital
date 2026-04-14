package com.ehospital.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.AdminPasswordHistory;

/**
 * Password history for reuse checks (last N rows ordered by {@code created_at} descending).
 */
@Repository
public interface AdminPasswordHistoryRepository extends JpaRepository<AdminPasswordHistory, UUID> {

    /**
     * Last three history rows for the admin, newest first. Used to reject reuse of recent passwords.
     */
    List<AdminPasswordHistory> findTop3ByAdminIdOrderByCreatedAtDesc(UUID adminId);
}
