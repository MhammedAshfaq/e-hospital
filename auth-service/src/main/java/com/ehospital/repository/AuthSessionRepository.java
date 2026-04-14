package com.ehospital.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.AuthSession;

@Repository
public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

    Optional<AuthSession> findByIdAndRefreshTokenJtiAndActiveTrue(UUID id, String refreshTokenJti);

    /** Newest first; multiple rows possible if duplicates exist in DB. */
    List<AuthSession> findByAdminIdAndDeviceIdAndActiveTrueOrderByUpdatedAtDesc(UUID adminId, String deviceId);

    Optional<AuthSession> findByIdAndAdminIdAndActiveTrue(UUID id, UUID adminId);

    List<AuthSession> findByAdminIdAndActiveTrueOrderByCreatedAtDesc(UUID adminId);

    /**
     * Bulk-revokes <strong>every</strong> active session row for this admin (all devices). Not limited to the
     * current request's session. Return value is the number of rows updated.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
                update AuthSession s
                set s.active = false,
                    s.revokedAt = :revokedAt
                where s.adminId = :adminId
                  and s.active = true
            """)
    int revokeAllActiveByAdminId(@Param("adminId") UUID adminId, @Param("revokedAt") LocalDateTime revokedAt);
}
