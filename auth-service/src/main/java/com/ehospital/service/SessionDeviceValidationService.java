package com.ehospital.service;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ehospital.domain.AuthSession;
import com.ehospital.repository.AuthSessionRepository;

import lombok.RequiredArgsConstructor;

/**
 * Loads server-side session for JWT {@code sid} and supports revocation on binding failure.
 */
@Service
@RequiredArgsConstructor
public class SessionDeviceValidationService {

    private final AuthSessionRepository authSessionRepository;

    @Transactional(readOnly = true)
    public Optional<AuthSession> findActiveSessionForPrincipal(UUID sessionId, UUID adminId) {
        return authSessionRepository.findByIdAndAdminIdAndActiveTrue(sessionId, adminId);
    }

    @Transactional
    public void revokeSession(AuthSession session) {
        session.setActive(false);
        session.setRevokedAt(LocalDateTime.now());
        authSessionRepository.save(session);
    }

    /** True when session row is usable for this request (not expired / revoked). */
    public boolean isSessionUsable(AuthSession session) {
        if (Boolean.FALSE.equals(session.getActive())) {
            return false;
        }
        if (session.getRevokedAt() != null) {
            return false;
        }
        return !session.getExpiresAt().isBefore(LocalDateTime.now());
    }

    /** Strict: session-bound device id must match request header (after trim). */
    public boolean deviceIdMatches(AuthSession session, String requestDeviceId) {
        String bound = session.getDeviceId();
        if (bound == null || bound.isBlank()) {
            return true;
        }
        if (requestDeviceId == null || requestDeviceId.isBlank()) {
            return false;
        }
        return Objects.equals(bound.trim(), requestDeviceId.trim());
    }

    public boolean userAgentMatches(AuthSession session, String requestUserAgent) {
        String stored = session.getUserAgent();
        if (stored == null || stored.isBlank()) {
            return true;
        }
        if (requestUserAgent == null || requestUserAgent.isBlank()) {
            return false;
        }
        return stored.trim().equals(requestUserAgent.trim());
    }

    public boolean clientIpMatches(AuthSession session, String requestIp) {
        String stored = session.getIpAddress();
        if (stored == null || stored.isBlank()) {
            return true;
        }
        if (requestIp == null || requestIp.isBlank()) {
            return false;
        }
        return stored.trim().equals(requestIp.trim());
    }
}
