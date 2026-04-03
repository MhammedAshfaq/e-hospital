package com.ehospital.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Issues and verifies JWTs for the auth service.
 * <ul>
 * <li><b>Access tokens</b> — signed with {@code auth.jwt.secret}; used as
 * Bearer credentials.</li>
 * <li><b>Refresh tokens</b> — signed with {@code auth.jwt.refresh-secret}; used
 * only on the refresh endpoint.</li>
 * </ul>
 */
@Service
public class JwtService {

        // -------------------------------------------------------------------------
        // Claim names (JWT registered + custom payload keys)
        // -------------------------------------------------------------------------

        private static final String CLAIM_ADMIN_TYPE = "admin_type";
        private static final String CLAIM_SESSION_ID = "sid";
        private static final String CLAIM_TENANT_ID = "tenant_id";
        private static final String CLAIM_ROLES = "roles";
        private static final String CLAIM_EMAIL = "email";
        private static final String CLAIM_TOKEN_USE = "token_use";
        private static final String TOKEN_USE_REFRESH = "refresh";

        // -------------------------------------------------------------------------
        // Dependencies (keys + issuer + TTLs)
        // -------------------------------------------------------------------------

        private final SecretKey accessSigningKey;
        private final SecretKey refreshSigningKey;
        private final String issuer;
        private final Duration accessTokenTtl;
        private final Duration refreshTokenTtl;

        public JwtService(
                        @Value("${auth.jwt.secret}") String secret,
                        @Value("${auth.jwt.refresh-secret}") String refreshSecret,
                        @Value("${auth.jwt.issuer}") String issuer,
                        @Value("${auth.jwt.access-token-ttl-seconds}") long accessTokenTtlSeconds,
                        @Value("${auth.jwt.refresh-token-ttl-seconds}") long refreshTokenTtlSeconds) {
                byte[] accessSecretBytes = secret.getBytes(StandardCharsets.UTF_8);
                byte[] refreshSecretBytes = refreshSecret.getBytes(StandardCharsets.UTF_8);

                validateMinimumKeyLength("auth.jwt.secret", accessSecretBytes);
                validateMinimumKeyLength("auth.jwt.refresh-secret", refreshSecretBytes);

                if (MessageDigest.isEqual(accessSecretBytes, refreshSecretBytes)) {
                        throw new IllegalStateException("auth.jwt.secret and auth.jwt.refresh-secret must be different");
                }

                this.accessSigningKey = Keys.hmacShaKeyFor(accessSecretBytes);
                this.refreshSigningKey = Keys.hmacShaKeyFor(refreshSecretBytes);
                this.issuer = issuer;
                this.accessTokenTtl = Duration.ofSeconds(accessTokenTtlSeconds);
                this.refreshTokenTtl = Duration.ofSeconds(refreshTokenTtlSeconds);
        }

        // -------------------------------------------------------------------------
        // Access token — issue / parse (HMAC with access secret)
        // -------------------------------------------------------------------------

        public String generateAccessToken(
                        UUID principalId,
                        String adminType,
                        UUID sessionId,
                        String email,
                        String tenantId,
                        List<String> roles) {
                Instant now = Instant.now();
                Instant expiresAt = now.plus(accessTokenTtl);

                Map<String, Object> claims = new HashMap<>();
                claims.put(CLAIM_ADMIN_TYPE, adminType);
                claims.put(CLAIM_SESSION_ID, sessionId.toString());
                claims.put(CLAIM_ROLES, roles);
                if (tenantId != null) {
                        claims.put(CLAIM_TENANT_ID, tenantId);
                }

                return Jwts.builder()
                                .subject(principalId.toString())
                                .issuer(issuer)
                                .issuedAt(Date.from(now))
                                .expiration(Date.from(expiresAt))
                                .claims(claims)
                                .claim(CLAIM_EMAIL, email)
                                .signWith(accessSigningKey)
                                .compact();
        }

        /**
         * Validates an <em>access</em> JWT and maps it to
         * {@link AuthenticatedPrincipal}.
         * Refresh tokens must not be passed here — use
         * {@link #parseRefreshToken(String)}.
         */
        public AuthenticatedPrincipal parse(String token) {
                Claims claims = Jwts.parser()
                                .verifyWith(accessSigningKey)
                                .requireIssuer(issuer)
                                .build()
                                .parseSignedClaims(token)
                                .getPayload();

                if (TOKEN_USE_REFRESH.equals(claims.get(CLAIM_TOKEN_USE, String.class))) {
                        throw new JwtException("Use the refresh endpoint with a refresh token");
                }

                @SuppressWarnings("unchecked")
                List<String> roles = claims.get(CLAIM_ROLES, List.class);

                return AuthenticatedPrincipal.builder()
                                .principalId(UUID.fromString(claims.getSubject()))
                                .principalType(claims.get(CLAIM_ADMIN_TYPE, String.class))
                                .sessionId(UUID.fromString(claims.get(CLAIM_SESSION_ID, String.class)))
                                .email(claims.get(CLAIM_EMAIL, String.class))
                                .tenantId(claims.get(CLAIM_TENANT_ID, String.class))
                                .roles(roles == null ? List.of() : roles)
                                .build();
        }

        // -------------------------------------------------------------------------
        // Refresh token — issue / parse (HMAC with refresh secret)
        // -------------------------------------------------------------------------

        /**
         * Signed refresh JWT; the client stores and sends this string as-is.
         * Session binding uses standard claim {@code jti}, mirrored in
         * {@link com.ehospital.domain.AuthSession#getRefreshTokenJti()}.
         */
        public String generateRefreshToken(
                        UUID adminId, String adminType, UUID sessionId, String email, String jti) {
                Instant now = Instant.now();
                Instant expiresAt = now.plus(refreshTokenTtl);

                Map<String, Object> claims = new HashMap<>();
                claims.put(CLAIM_ADMIN_TYPE, adminType);
                claims.put(CLAIM_SESSION_ID, sessionId.toString());
                claims.put(CLAIM_EMAIL, email);
                claims.put(CLAIM_TOKEN_USE, TOKEN_USE_REFRESH);

                return Jwts.builder()
                                .subject(adminId.toString())
                                .issuer(issuer)
                                .issuedAt(Date.from(now))
                                .expiration(Date.from(expiresAt))
                                .id(jti)
                                .claims(claims)
                                .signWith(refreshSigningKey)
                                .compact();
        }

        public RefreshTokenClaims parseRefreshToken(String token) {
                Claims claims = Jwts.parser()
                                .verifyWith(refreshSigningKey)
                                .requireIssuer(issuer)
                                .build()
                                .parseSignedClaims(token)
                                .getPayload();

                if (!TOKEN_USE_REFRESH.equals(claims.get(CLAIM_TOKEN_USE, String.class))) {
                        throw new JwtException("Not a refresh token");
                }

                String jti = claims.getId();
                if (jti == null || jti.isBlank()) {
                        throw new JwtException("Refresh token missing jti");
                }

                return new RefreshTokenClaims(
                                UUID.fromString(claims.getSubject()),
                                UUID.fromString(claims.get(CLAIM_SESSION_ID, String.class)),
                                jti,
                                claims.get(CLAIM_EMAIL, String.class));
        }

        // -------------------------------------------------------------------------
        // TTL helpers (for API responses)
        // -------------------------------------------------------------------------

        public long getAccessTokenTtlSeconds() {
                return accessTokenTtl.toSeconds();
        }

        public long getRefreshTokenTtlSeconds() {
                return refreshTokenTtl.toSeconds();
        }

        // -------------------------------------------------------------------------
        // Types
        // -------------------------------------------------------------------------

        public record RefreshTokenClaims(UUID principalId, UUID sessionId, String jti, String email) {
        }

        // -------------------------------------------------------------------------
        // Key material
        // -------------------------------------------------------------------------

        private static void validateMinimumKeyLength(String propertyName, byte[] keyBytes) {
                if (keyBytes.length < 32) {
                        throw new IllegalStateException(propertyName + " must be at least 32 bytes");
                }
        }
}
