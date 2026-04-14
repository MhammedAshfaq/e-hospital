package com.ehospital.mapper;

import org.springframework.stereotype.Component;

import com.ehospital.domain.AuthSession;
import com.ehospital.dto.SessionResponse;

/**
 * Maps {@link AuthSession} entities to {@link SessionResponse} for session listing APIs.
 */
@Component
public class SessionResponseMapper {

    public SessionResponse toSessionResponse(AuthSession session) {
        return SessionResponse.builder()
                .sessionId(session.getId())
                .deviceId(session.getDeviceId())
                .deviceName(session.getDeviceName())
                .ipAddress(session.getIpAddress())
                .userAgent(session.getUserAgent())
                .expiresAt(session.getExpiresAt())
                .createdAt(session.getCreatedAt())
                .updatedAt(session.getUpdatedAt())
                .build();
    }
}
