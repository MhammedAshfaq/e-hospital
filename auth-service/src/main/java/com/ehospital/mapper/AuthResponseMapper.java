package com.ehospital.mapper;

import java.util.List;

import org.springframework.stereotype.Component;

import com.ehospital.domain.Admin;
import com.ehospital.domain.AuthSession;
import com.ehospital.dto.AuthResponse;
import com.ehospital.security.JwtService;

import lombok.RequiredArgsConstructor;

/**
 * Maps domain auth state to {@link AuthResponse}; keeps
 * {@link com.ehospital.service.AuthService} free of DTO assembly.
 */
@Component
@RequiredArgsConstructor
public class AuthResponseMapper {

    private final JwtService jwtService;

    public AuthResponse toAuthResponse(
            Admin admin,
            AuthSession session,
            List<String> roles,
            String adminType,
            String accessToken,
            String refreshToken) {
        return AuthResponse.builder()
                .adminId(admin.getId())
                .adminType(adminType)
                .email(admin.getEmail())
                .adminRoles(roles)
                .sessionId(session.getId())
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .accessTokenExpiresInSeconds(jwtService.getAccessTokenTtlSeconds())
                .refreshTokenExpiresInSeconds(jwtService.getRefreshTokenTtlSeconds())
                .build();
    }
}
