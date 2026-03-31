package com.ehospital.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.Role;
import com.ehospital.domain.enums.RoleTypes;

@Repository
public interface RoleRepository extends JpaRepository<Role, UUID> {
    Optional<Role> findByName(RoleTypes name);

    List<Role> findByActiveTrueOrderByNameAsc();
}
