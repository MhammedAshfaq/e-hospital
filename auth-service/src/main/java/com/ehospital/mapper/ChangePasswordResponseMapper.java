package com.ehospital.mapper;

import org.springframework.stereotype.Component;

import com.ehospital.domain.Admin;
import com.ehospital.dto.ChangePasswordResponse;

/**
 * Maps {@link Admin} to {@link ChangePasswordResponse}; keeps {@link com.ehospital.service.AdminPasswordService}
 * free of DTO assembly.
 */
@Component
public class ChangePasswordResponseMapper {

    public static final String SUCCESS_MESSAGE =
            "Password updated successfully. All sessions have been signed out for your security; please sign in again with your new password.";

    public ChangePasswordResponse toChangePasswordResponse(Admin admin) {
        return ChangePasswordResponse.builder()
                .message(SUCCESS_MESSAGE)
                .admin(toAdminSummary(admin))
                .build();
    }

    public ChangePasswordResponse.AdminSummary toAdminSummary(Admin admin) {
        return ChangePasswordResponse.AdminSummary.builder()
                .id(admin.getId())
                .email(admin.getEmail())
                .firstName(admin.getFirstName())
                .lastName(admin.getLastName())
                .passwordChangedAt(admin.getPasswordChangedAt())
                .build();
    }
}
