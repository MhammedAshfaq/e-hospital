package com.ehospital.web;

import org.springframework.stereotype.Component;

import com.ehospital.exception.BadRequestException;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class DeviceMetadataExtractor {

    private static final String HEADER_DEVICE_ID = "X-Device-Id";
    private static final String HEADER_DEVICE_NAME = "X-Device-Name";
    private static final String HEADER_FCM_TOKEN = "X-Fcm-Token";
    private static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
    private static final String HEADER_REAL_IP = "X-Real-IP";
    private static final String HEADER_USER_AGENT = "User-Agent";

    public DeviceContext extract(HttpServletRequest request, boolean required) {
        DeviceContext deviceContext = new DeviceContext(
                trimToNull(request.getHeader(HEADER_DEVICE_ID)),
                trimToNull(request.getHeader(HEADER_DEVICE_NAME)),
                trimToNull(request.getHeader(HEADER_USER_AGENT)),
                extractClientIp(request),
                trimToNull(request.getHeader(HEADER_FCM_TOKEN)));

        if (required) {
            validateRequired(deviceContext);
        }

        return deviceContext;
    }

    /** Resolved client IP (X-Forwarded-For, X-Real-IP, or remote address). */
    public String extractClientIp(HttpServletRequest request) {
        String forwardedFor = trimToNull(request.getHeader(HEADER_FORWARDED_FOR));
        if (forwardedFor != null) {
            int commaIndex = forwardedFor.indexOf(',');
            return commaIndex >= 0 ? forwardedFor.substring(0, commaIndex).trim() : forwardedFor;
        }

        String realIp = trimToNull(request.getHeader(HEADER_REAL_IP));
        if (realIp != null) {
            return realIp;
        }

        return trimToNull(request.getRemoteAddr());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateRequired(DeviceContext deviceContext) {
        if (deviceContext.deviceId() == null) {
            throw new BadRequestException("Missing required header: X-Device-Id");
        }
        if (deviceContext.deviceName() == null) {
            throw new BadRequestException("Missing required header: X-Device-Name");
        }
    }
}
