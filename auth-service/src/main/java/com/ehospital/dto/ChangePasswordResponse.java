package com.ehospital.dto;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Successful password change; all sessions were revoked — sign in again with the new password.")
public class ChangePasswordResponse {

    @Schema(description = "Human-readable outcome for the client", example = "Password updated successfully. All sessions have been signed out; please sign in again.")
    private String message;

    @Schema(description = "Basic account info for the user who changed the password")
    private AdminSummary admin;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Non-sensitive admin profile fields")
    public static class AdminSummary {

        @Schema(example = "550e8400-e29b-41d4-a716-446655440000")
        private UUID id;

        @Schema(example = "admin@hospital.example")
        private String email;

        @Schema(example = "Jane")
        private String firstName;

        @Schema(example = "Doe")
        private String lastName;

        @Schema(description = "When the password was last changed (UTC)", example = "2026-04-03T12:00:00Z")
        private Instant passwordChangedAt;
    }
}
