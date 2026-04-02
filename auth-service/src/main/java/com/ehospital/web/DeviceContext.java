package com.ehospital.web;

public record DeviceContext(
        String deviceId,
        String deviceName,
        String userAgent,
        String ipAddress,
        String fcmToken) {
}
