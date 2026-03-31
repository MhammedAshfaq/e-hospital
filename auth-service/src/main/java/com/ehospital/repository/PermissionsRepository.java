package com.ehospital.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ehospital.domain.Permissions;

@Repository
public interface PermissionsRepository extends JpaRepository<Permissions, UUID> {
    List<Permissions> findAllByOrderByCodeAsc();
}
