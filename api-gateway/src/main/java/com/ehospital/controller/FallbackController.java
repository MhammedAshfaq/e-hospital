package com.ehospital.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
public class FallbackController {

    @RequestMapping("/fallback/auth")
    public ResponseEntity<Map<String, Object>> authFallback() {
        return buildFallbackResponse("Auth Service", "Authentication service is temporarily unavailable. Please try again later.");
    }

    @RequestMapping("/fallback/user")
    public ResponseEntity<Map<String, Object>> userFallback() {
        return buildFallbackResponse("User Service", "User service is temporarily unavailable. Please try again later.");
    }

    @RequestMapping("/fallback/notification")
    public ResponseEntity<Map<String, Object>> notificationFallback() {
        return buildFallbackResponse("Notification Service", "Notification service is temporarily unavailable. Please try again later.");
    }

    private ResponseEntity<Map<String, Object>> buildFallbackResponse(String service, String message) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "status", 503,
                "service", service,
                "message", message,
                "timestamp", LocalDateTime.now().toString()
        ));
    }
}
