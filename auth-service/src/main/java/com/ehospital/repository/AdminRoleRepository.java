package com.ehospital.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.AdminRole;
import com.ehospital.domain.enums.RoleTypes;

@Repository
public interface AdminRoleRepository extends JpaRepository<AdminRole, UUID> {

    /**
     * All active role names for this admin (alphabetical). Use for JWT claims and checks that must see
     * every active role (e.g. {@link RoleTypes#PLATFORM_ADMIN}).
     */
    @Query("""
            select r.name
            from AdminRole ar
            join Role r on r.id = ar.roleId
            where ar.adminId = :adminId
              and ar.active = true
              and r.active = true
            order by r.name asc
            """)
    List<RoleTypes> findAllActiveRoleNamesByAdminId(@Param("adminId") UUID adminId);

    /**
     * Active {@link AdminRole} rows, most recently updated assignment first.
     */
    @Query("""
            select ar
            from AdminRole ar
            join Role r on r.id = ar.roleId
            where ar.adminId = :adminId
              and ar.active = true
              and r.active = true
            order by ar.updatedAt desc
            """)
    List<AdminRole> findActiveAdminRolesByAdminIdOrderByUpdatedAtDesc(
            @Param("adminId") UUID adminId, Pageable pageable);

    default Optional<AdminRole> findCurrentAdminRoleByAdminId(UUID adminId) {
        List<AdminRole> first =
                findActiveAdminRolesByAdminIdOrderByUpdatedAtDesc(adminId, PageRequest.of(0, 1));
        return first.isEmpty() ? Optional.empty() : Optional.of(first.get(0));
    }

    @Query("""
            select r.name
            from AdminRole ar
            join Role r on r.id = ar.roleId
            where ar.adminId = :adminId
              and ar.active = true
              and r.active = true
            order by ar.updatedAt desc
            """)
    List<RoleTypes> findActiveRoleNamesByAdminIdOrderByUpdatedAtDesc(
            @Param("adminId") UUID adminId, Pageable pageable);

    /**
     * Single “current” role: the active assignment with the latest {@link AdminRole#getUpdatedAt()}.
     * Not a list — use {@link #findAllActiveRoleNamesByAdminId(UUID)} when you need every active role.
     */
    default Optional<RoleTypes> findCurrentActiveRoleNameByAdminId(UUID adminId) {
        List<RoleTypes> first =
                findActiveRoleNamesByAdminIdOrderByUpdatedAtDesc(adminId, PageRequest.of(0, 1));
        return first.isEmpty() ? Optional.empty() : Optional.of(first.get(0));
    }

    Optional<AdminRole> findByAdminIdAndRoleId(UUID adminId, UUID roleId);

    List<AdminRole> findByAdminId(UUID adminId);

    @Modifying
    @Query("""
            update AdminRole ar
            set ar.active = false
            where ar.adminId = :adminId
            """)
    int deactivateAllByAdminId(@Param("adminId") UUID adminId);
}
