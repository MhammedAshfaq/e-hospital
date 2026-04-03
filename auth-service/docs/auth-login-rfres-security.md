# Auth Login + Refresh Security Review

Date: 2026-04-03
Scope: `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh` and supporting auth-security code paths.

## Executive Summary

The module had a good token/session baseline (separate token types, refresh `sid+jti` binding, rotation on refresh), but it still exposed practical hardening gaps around credential enumeration, header trust, secret hygiene, and public endpoint exposure.

This review includes both:
1. A vulnerability check.
2. Immediate code hardening changes already applied.

## Findings

| Severity | Area | Status | Detail |
|---|---|---|---|
| High | Login enumeration + timing side-channel | Fixed | Unknown email path previously returned earlier than bad-password path, and inactive account returned a distinct `403` message. |
| High | JWT secret hardening | Fixed | Access and refresh secrets were not enforced as distinct and minimum strength was not enforced in code. |
| Medium | Forwarded IP header trust | Fixed | `X-Forwarded-For`/`X-Real-IP` could be trusted even when trust flag was false. |
| Medium | Overly public docs/actuator endpoints | Fixed (baseline tightened) | OpenAPI/Swagger and full actuator exposure were `permitAll` by default. |
| Low | Auth failure logging amplification | Fixed | Expected auth failures were logged as `error`, increasing noise under brute-force attempts. |
| Medium | Rate limiting for `/login` and `/refresh` | Open | No in-service throttling or gateway policy in this module yet. |
| Medium | Refresh replay race hardening | Open | Old refresh JWT replay is blocked by `sid+jti`, but concurrent refresh race handling can be further tightened with atomic rotation. |

## Changes Applied

### 1) Login API hardened
- File: `auth-service/src/main/java/com/ehospital/service/AuthService.java`
- Unknown user and known user now both execute bcrypt comparison (dummy hash for unknown user).
- Inactive account no longer returns a distinct account-state error from login.
- Login now returns uniform `401 Invalid credentials` for invalid auth scenarios.

### 2) JWT security hardening
- File: `auth-service/src/main/java/com/ehospital/security/JwtService.java`
- Enforced minimum secret length (`>= 32` bytes).
- Enforced `auth.jwt.secret` and `auth.jwt.refresh-secret` must be different.
- Removed key-length byte-repeat expansion behavior.

### 3) Trusted-proxy IP handling fixed
- File: `auth-service/src/main/java/com/ehospital/web/DeviceMetadataExtractor.java`
- `X-Forwarded-For` / `X-Real-IP` are only used when `auth.device.trust-forwarded-headers=true`.
- Otherwise, server uses `request.getRemoteAddr()`.

### 4) Security endpoint exposure tightened
- File: `auth-service/src/main/java/com/ehospital/config/SecurityConfig.java`
- Public auth endpoints remain allowed (`/login`, `/refresh`, `/forgot-password`, `/reset-password`).
- Health endpoint remains public for probes (`/actuator/health`).
- Public actuator and API docs are now controlled by flags:
  - `auth.security.public-actuator-enabled` (default `false`)
  - `auth.security.public-docs-enabled` (default `false`)

### 5) Auth error logging severity adjusted
- File: `auth-service/src/main/java/com/ehospital/exception/GlobalExceptionHandler.java`
- `401/403` auth failures downgraded from `error` to `warn`.
- Non-auth client errors logged as `info`.
- 5xx remains `error`.

### 6) Config defaults updated
- File: `auth-service/src/main/resources/application.yml`
- Added secure defaults for `auth.security.*` flags (both `false`).
- Updated fallback refresh secret to a value different from the access secret.

## Validation

Command run:
- `./mvnw -pl auth-service test`

Result:
- `BUILD SUCCESS`

## Remaining Security Plan (Next)

### Phase 1 (Immediate)
1. Add gateway rate limits for `/api/v1/auth/login` and `/api/v1/auth/refresh` (per-IP and burst controls).
2. Add alerting for repeated auth failures by IP/email fingerprint.

### Phase 2 (Short term)
1. Add refresh-token atomic rotation (compare-and-swap update by `sid+jti`) to reduce concurrent replay race window.
2. Add integration tests for:
   - unknown user vs bad password response uniformity,
   - inactive account generic response,
   - forwarded-header trust toggle,
   - docs/actuator exposure flags.

### Phase 3 (Hardening backlog)
1. Optional in-service rate limiting as defense in depth.
2. Add suspicious login/refresh telemetry hooks (risk scoring, anomaly detection).
