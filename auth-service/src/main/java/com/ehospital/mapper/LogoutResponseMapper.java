package com.ehospital.mapper;

import org.springframework.stereotype.Component;

import com.ehospital.domain.AuthSession;
import com.ehospital.dto.LogoutResponse;
import com.ehospital.security.AuthenticatedPrincipal;

/**
 * Maps logout domain state to {@link LogoutResponse}; keeps {@link com.ehospital.service.AuthService} free of DTO assembly.
 */
@Component
public class LogoutResponseMapper {

    public static final String SUCCESS_MESSAGE =
            "You have been signed out from this device. This session can no longer be used.";

    public LogoutResponse toLogoutResponse(AuthenticatedPrincipal principal, AuthSession session) {
        return LogoutResponse.builder()
                .message(SUCCESS_MESSAGE)
                .userId(principal.getPrincipalId())
                .email(principal.getEmail())
                .device(
                        LogoutResponse.DeviceInfo.builder()
                                .deviceId(session.getDeviceId())
                                .deviceName(session.getDeviceName())
                                .build())
                .build();
    }
}
