# Auth Service — Authorized API Request Lifecycle

This document describes how **login**, **Bearer (access) JWT**, **server-side session**, and **device binding** work together in **auth-service**, and what is validated on each request. It complements [07-security.md](./07-security.md).

---

## 1. Concepts (two layers)

| Layer | What it is | Purpose |
|----------|------------|---------|
| **Access JWT** | Stateless signed token (`Authorization: Bearer …`) | Proves identity, carries `sid` (session id), roles, email, etc. |
| **Session row (`sessions`)** | DB record for refresh rotation, device binding, revocation | Server-side truth for **active / revoked / expiry** and **device id** |

**Important:** A valid JWT signature does **not** mean the session is still valid. After **logout** or **revocation**, the session row is inactive; the **session validation filter** rejects the request even if the JWT has not expired yet.

### Standard JSON envelope (`ApiEnvelope`)

Controller responses (and `GlobalExceptionHandler` errors) use **`ApiEnvelope<T>`**:

| Field | Meaning |
|-------|--------|
| **`success`** | `true` for 2xx, `false` for errors |
| **`status`** | HTTP status code (e.g. 200, 400) |
| **`message`** | Short summary (per-endpoint via `@ApiSuccessMessage` on success; exception message on error) |
| **`data`** | Payload (`AuthResponse`, `LogoutResponse`, etc.), or **`null`** (e.g. logout-all, 204 reset) |

Implemented by **`GlobalResponseHandler`** (`com.ehospital.web.GlobalResponseHandler`, Spring `ResponseBodyAdvice`). **Exceptions** from `GlobalExceptionHandler` return **`ApiEnvelope<ErrorResponse>`** so the same shape applies. **Note:** JSON errors written **directly from servlet filters** (e.g. session/device validation) may still use the legacy **`ErrorResponse`** root object until those paths are aligned.

---

## 2. Login (no Bearer JWT yet)

1. Client calls **`POST /api/v1/auth/login`** with credentials and device headers (`X-Device-Id`, `X-Device-Name`, etc. per `DeviceMetadataExtractor` / `@CurrentDevice`).
2. Endpoint is **`permitAll`** (see `SecurityConfig`).
3. **`AuthEndpointRateLimitFilter`** may rate-limit **`POST`** to `/login` and `/refresh` (config: `auth.rate-limit.*`).
4. **`AuthService.login`** validates credentials, creates or updates **`AuthSession`**, issues **access JWT** and **refresh JWT** (refresh bound to session JTI).
5. Client stores tokens and sends **the same `X-Device-Id`** on subsequent Bearer calls as at login.

---

## 3. Authorized request — filter chain order

For requests that require authentication (`anyRequest().authenticated()`), filters run in this **order** (before the controller):

1. **`HttpRequestLoggingFilter`** — optional request logging (`auth.http-request-logging.*`).
2. **`AuthEndpointRateLimitFilter`** — only for **`POST`** paths ending with `/api/v1/auth/login` or `/api/v1/auth/refresh` (other paths pass through).
3. **`JwtAuthenticationFilter`** — access JWT verification (see §4).
4. **`SessionDeviceValidationFilter`** — loads session and validates device binding (see §5).

Then Spring Security authorizes the request, then **`DispatcherServlet`** → controller.

**Code:** `SecurityConfig` — `addFilterBefore` / `addFilterAfter` registrations for the above.

---

## 4. Access JWT verification (`JwtAuthenticationFilter` + `JwtService`)

**When:** `Authorization` header is present and starts with `Bearer `.

**What happens:**

1. Token string is passed to **`JwtService.parse(accessToken)`** (access secret only).
2. **Cryptographic verification:** signature, issuer (`auth.jwt.issuer`), expiry.
3. **Reject** if the token is a **refresh** token (wrong `token_use` claim).
4. On success, build **`AuthenticatedPrincipal`** with at least:
   - `principalId` (admin id)
   - `sessionId` (from JWT claim **`sid`**)
   - `email`, `roles`, etc.

5. Set **`SecurityContextHolder`** with `UsernamePasswordAuthenticationToken`.

**If there is no `Authorization` header** (or not Bearer), the filter does not authenticate; protected routes may then return **401** from Spring Security.

**Classes:** `JwtAuthenticationFilter`, `JwtService`, `AuthenticatedPrincipal`.

---

## 5. Session + device validation (`SessionDeviceValidationFilter`)

**When:** `auth.session.validation.enabled` is **true** (default), and the security context has an authenticated **`AuthenticatedPrincipal`** (not anonymous).

**Skipped when:** validation disabled, or user not authenticated as `AuthenticatedPrincipal` (e.g. public endpoints).

**Steps (in order):**

| Step | Check | On failure |
|------|--------|------------|
| A | Load session: **`findByIdAndAdminIdAndActiveTrue(sessionId, adminId)`** — same ids as in JWT | **401** `"Invalid or expired session"` |
| B | **`isSessionUsable(session)`** — `active == true`, `revokedAt == null`, `expiresAt` not in the past | **401** `"Invalid or expired session"` |
| C | **`X-Device-Id`** present if `auth.session.device-validation.require-header` is **true** (default) | **401** `"Missing X-Device-Id"` |
| D | **`deviceIdMatches`** — request header vs `session.deviceId` (if session has a stored device id) | **401** `"Device does not match this session"` |
| E | **Strict User-Agent** (`auth.session.device-validation.strict-user-agent`) — optional | **401** if mismatch |
| F | **Strict IP** (`auth.session.device-validation.strict-ip`) — optional | **401** if mismatch |

If **`strict-user-agent`** / **`strict-ip`** are **false**, mismatch may only be **logged** (debug), not rejected.

**On any deny:** JSON **`ErrorResponse`**, security context cleared.

**Optional:** **`auth.session.device-validation.revoke-on-mismatch`** — if true, mismatch can **revoke** the session before responding.

**Classes:** `SessionDeviceValidationFilter`, `SessionDeviceValidationService`, `DeviceMetadataExtractor` (for client IP).

---

## 6. Example: login → call logout

```mermaid
sequenceDiagram
    participant C as Client
    participant L as HttpRequestLoggingFilter
    participant R as AuthEndpointRateLimitFilter
    participant J as JwtAuthenticationFilter
    participant S as SessionDeviceValidationFilter
    participant A as AuthController / AuthService

    C->>L: POST /logout + Bearer access + X-Device-Id
    L->>R: chain
    R->>J: chain (not login/refresh POST rate limit path only)
    J->>J: Parse access JWT, set AuthenticatedPrincipal
    J->>S: chain
    S->>S: Load active session by sid + adminId
    S->>S: Session usable + X-Device-Id matches session
    S->>A: chain
    A->>A: Revoke session, return LogoutResponse
```

After logout, the session row is **inactive**. The next Bearer request with the **same** access token still **parses** in `JwtAuthenticationFilter`, but **`SessionDeviceValidationFilter`** fails at step **A** or **B** (no active session) → **401**.

---

## 7. Refresh token flow (different path)

- **`POST /api/v1/auth/refresh`** is **`permitAll`**.
- Client sends **refresh token** in the body (not the access Bearer flow for session filter).
- **`AuthService.refresh`** validates **refresh** JWT with **`JwtService.parseRefreshToken`**, then loads session with **`findByIdAndRefreshTokenJtiAndActiveTrue`** — so **logout** (session inactive) **blocks** refresh.

**Session/device filter** does not apply the same way because there is typically **no access-token Bearer** authentication on that request.

---

## 8. Configuration reference (auth-service)

| Property | Default | Effect |
|----------|---------|--------|
| `auth.session.validation.enabled` | `true` | Master switch for `SessionDeviceValidationFilter` |
| `auth.session.device-validation.require-header` | `true` | Require `X-Device-Id` on authenticated requests |
| `auth.session.device-validation.strict-user-agent` | `false` | Reject if User-Agent does not match session |
| `auth.session.device-validation.strict-ip` | `false` | Reject if client IP does not match session |
| `auth.session.device-validation.revoke-on-mismatch` | `false` | Revoke session on device/UA/IP mismatch |
| `auth.rate-limit.enabled` | `true` | Rate limit for login/refresh POST |
| `auth.jwt.access-token-ttl-seconds` | `900` | Access JWT lifetime |
| `auth.jwt.refresh-token-ttl-seconds` | `2592000` | Refresh JWT lifetime |

---

## 9. Source files (quick map)

| Concern | Main classes |
|---------|----------------|
| Security filter chain | `com.ehospital.config.SecurityConfig` |
| Access JWT | `JwtAuthenticationFilter`, `JwtService` |
| Session + device | `SessionDeviceValidationFilter`, `SessionDeviceValidationService` |
| Principal | `AuthenticatedPrincipal` |
| Login device headers (controller) | `CurrentDeviceArgumentResolver`, `DeviceMetadataExtractor`, `@CurrentDevice` |
| OpenAPI header docs | `com.ehospital.annotation.BearerDeviceHeaders` |
| Logout | `AuthService.logout`, `LogoutResponseMapper` |

---

*Last updated: 2026-04-13*
