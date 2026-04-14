package com.ehospital.security;

import java.io.IOException;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.ehospital.domain.AuthSession;
import com.ehospital.exception.ErrorResponse;
import com.ehospital.service.SessionDeviceValidationService;
import com.ehospital.web.DeviceMetadataExtractor;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * After JWT validation: loads session by {@code sid}, checks active/expiry/revocation, then optionally
 * enforces {@code X-Device-Id} (and optionally UA/IP) against the stored session.
 */
@Component
@RequiredArgsConstructor
public class SessionDeviceValidationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SessionDeviceValidationFilter.class);

    private static final String HEADER_DEVICE_ID = "X-Device-Id";

    private final SessionDeviceValidationService sessionDeviceValidationService;
    private final DeviceMetadataExtractor deviceMetadataExtractor;
    private final ObjectMapper objectMapper;

    @Value("${auth.session.validation.enabled:true}")
    private boolean validationEnabled;

    @Value("${auth.session.device-validation.require-header:true}")
    private boolean requireDeviceHeader;

    @Value("${auth.session.device-validation.strict-user-agent:false}")
    private boolean strictUserAgent;

    @Value("${auth.session.device-validation.strict-ip:false}")
    private boolean strictIp;

    @Value("${auth.session.device-validation.revoke-on-mismatch:false}")
    private boolean revokeOnMismatch;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (!validationEnabled) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null
                || !auth.isAuthenticated()
                || auth instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }

        Object principalObj = auth.getPrincipal();
        if (!(principalObj instanceof AuthenticatedPrincipal principal)) {
            filterChain.doFilter(request, response);
            return;
        }

        var sessionOpt =
                sessionDeviceValidationService.findActiveSessionForPrincipal(
                        principal.getSessionId(), principal.getPrincipalId());
        if (sessionOpt.isEmpty()) {
            deny(request, response, HttpStatus.UNAUTHORIZED, "Invalid or expired session");
            return;
        }

        AuthSession session = sessionOpt.get();
        if (!sessionDeviceValidationService.isSessionUsable(session)) {
            deny(request, response, HttpStatus.UNAUTHORIZED, "Invalid or expired session");
            return;
        }

        String deviceHeader = trimToNull(request.getHeader(HEADER_DEVICE_ID));
        if (requireDeviceHeader && (deviceHeader == null || deviceHeader.isBlank())) {
            deny(request, response, HttpStatus.UNAUTHORIZED, "Missing X-Device-Id");
            return;
        }

        if (!sessionDeviceValidationService.deviceIdMatches(session, deviceHeader)) {
            handleMismatch(request, response, session, "Device does not match this session");
            return;
        }

        String ua = request.getHeader(HttpHeaders.USER_AGENT);
        if (strictUserAgent && !sessionDeviceValidationService.userAgentMatches(session, ua)) {
            handleMismatch(request, response, session, "Client does not match this session");
            return;
        }
        if (!strictUserAgent
                && ua != null
                && session.getUserAgent() != null
                && !sessionDeviceValidationService.userAgentMatches(session, ua)) {
            log.debug("User-Agent drift for session {} (non-strict mode)", session.getId());
        }

        String clientIp = deviceMetadataExtractor.extractClientIp(request);
        if (strictIp && !sessionDeviceValidationService.clientIpMatches(session, clientIp)) {
            handleMismatch(request, response, session, "Client does not match this session");
            return;
        }
        if (!strictIp
                && clientIp != null
                && session.getIpAddress() != null
                && !sessionDeviceValidationService.clientIpMatches(session, clientIp)) {
            log.debug("IP drift for session {} (non-strict mode)", session.getId());
        }

        filterChain.doFilter(request, response);
    }

    private void handleMismatch(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthSession session,
            String message)
            throws IOException {
        if (revokeOnMismatch) {
            sessionDeviceValidationService.revokeSession(session);
        }
        deny(request, response, HttpStatus.UNAUTHORIZED, message);
    }

    private void deny(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message)
            throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(
                response.getOutputStream(),
                ErrorResponse.builder()
                        .timestamp(Instant.now())
                        .status(status.value())
                        .error(status.getReasonPhrase())
                        .message(message)
                        .path(request.getRequestURI())
                        .build());
    }

    private static String trimToNull(String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }
}
