package com.ehospital.dto;

import com.ehospital.validation.AssignableRoleTypes;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssignAdminRolesRequest {

    /**
     * Role name (case-insensitive), e.g. {@code "SUB_ADMIN"}. Unknown strings fail validation with 400;
     * {@link AssignableRoleTypes#excluded()} (default {@code PLATFORM_ADMIN}) is also rejected.
     */
    @NotBlank(message = "Role is required")
    @AssignableRoleTypes
    private String role;
}
