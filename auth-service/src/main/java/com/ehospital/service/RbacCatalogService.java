package com.ehospital.service;

import java.util.List;

import com.ehospital.dto.PermissionResponse;
import com.ehospital.dto.RoleResponse;

/**
 * Read-only RBAC catalog (roles and permissions). Implemented by {@link AuthService}.
 */
public interface RbacCatalogService {

    List<RoleResponse> getRoles();

    List<PermissionResponse> getPermissions();
}
