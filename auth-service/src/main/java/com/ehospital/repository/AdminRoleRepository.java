package com.ehospital.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.AdminRole;
import com.ehospital.domain.enums.RoleTypes;

@Repository
public interface AdminRoleRepository extends JpaRepository<AdminRole, UUID> {

    @Query("""
                select r.name
                from AdminRole ar
                join Role r on r.id = ar.roleId
                where ar.adminId = :adminId
                  and ar.active = true
                  and r.active = true
                order by r.name asc
            """)
    List<RoleTypes> findActiveRoleNamesByAdminId(@Param("adminId") UUID adminId);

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
