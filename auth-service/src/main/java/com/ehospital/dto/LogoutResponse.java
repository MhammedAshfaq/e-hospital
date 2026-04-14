package com.ehospital.dto;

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
@Schema(description = "Logout confirmation with non-sensitive user and device context for the revoked session.")
public class LogoutResponse {

    @Schema(description = "Outcome message for the client", example = "You have been signed out from this device.")
    private String message;

    @Schema(example = "550e8400-e29b-41d4-a716-446655440000")
    private UUID userId;

    @Schema(example = "admin@hospital.example")
    private String email;

    @Schema(description = "Device bound to the session that was revoked")
    private DeviceInfo device;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Session device identifiers (same as at login)")
    public static class DeviceInfo {

        @Schema(example = "a3f9b7c2d4e6f8019ab3cdef45678901")
        private String deviceId;

        @Schema(example = "Chrome on MacBook")
        private String deviceName;
    }
}
