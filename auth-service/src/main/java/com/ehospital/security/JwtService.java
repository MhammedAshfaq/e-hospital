package com.ehospital.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private static final String PRINCIPAL_TYPE = "ptype";
    private static final String SESSION_ID = "sid";
    private static final String TENANT_ID = "tenant_id";
    private static final String ROLES = "roles";
    private static final String EMAIL = "email";

    private final SecretKey signingKey;
    private final String issuer;
    private final String audience;
    private final Duration accessTokenTtl;

    public JwtService(
            @Value("${auth.jwt.secret:replace-this-with-a-very-long-development-secret-key-1234567890}") String secret,
            @Value("${auth.jwt.issuer:auth-service}") String issuer,
            @Value("${auth.jwt.audience:api-gateway}") String audience,
            @Value("${auth.jwt.access-token-ttl-seconds:900}") long accessTokenTtlSeconds) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.signingKey = Keys.hmacShaKeyFor(normalizeKeyLength(keyBytes));
        this.issuer = issuer;
        this.audience = audience;
        this.accessTokenTtl = Duration.ofSeconds(accessTokenTtlSeconds);
    }

    public String generateAccessToken(
            UUID principalId,
            String principalType,
            UUID sessionId,
            String email,
            String tenantId,
            List<String> roles) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(accessTokenTtl);

        Map<String, Object> claims = Map.of(
                PRINCIPAL_TYPE, principalType,
                SESSION_ID, sessionId.toString(),
                TENANT_ID, tenantId,
                ROLES, roles);

        return Jwts.builder()
                .subject(principalId.toString())
                .issuer(issuer)
                .audience().add(audience).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claims(claims)
                .claim(EMAIL, email)
                .signWith(signingKey)
                .compact();
    }

    public AuthenticatedPrincipal parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        @SuppressWarnings("unchecked")
        List<String> roles = claims.get(ROLES, List.class);

        return AuthenticatedPrincipal.builder()
                .principalId(UUID.fromString(claims.getSubject()))
                .principalType(claims.get(PRINCIPAL_TYPE, String.class))
                .sessionId(UUID.fromString(claims.get(SESSION_ID, String.class)))
                .email(claims.get(EMAIL, String.class))
                .tenantId(claims.get(TENANT_ID, String.class))
                .roles(roles == null ? List.of() : roles)
                .build();
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtl.toSeconds();
    }

    private byte[] normalizeKeyLength(byte[] keyBytes) {
        if (keyBytes.length >= 32) {
            return keyBytes;
        }

        byte[] expanded = new byte[32];
        for (int i = 0; i < expanded.length; i++) {
            expanded[i] = keyBytes[i % keyBytes.length];
        }
        return expanded;
    }
}
