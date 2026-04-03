# Login & refresh security review — findings and remediation planner


Review scope: `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, supporting code (`AuthService`, `JwtService`, `SecurityConfig`, `JwtAuthenticationFilter`), and deployment exposure.


---


## Summary


The design has **solid foundations**: separate HMAC keys for access vs refresh JWTs, refresh bound to server-side `jti` + session row, rotation on refresh, generic “Invalid credentials” on failed login, CSRF disabled appropriately for stateless Bearer APIs.


Several **gaps** remain for production hardening: **no rate limiting** in-service, **account-state leakage** on login, **timing side channel** for email enumeration, **open Swagger/actuator** in default security config, **logging/ops** risks under attack, and **operational** requirements (strong secrets, gateway policies).


---


## Findings (prioritized)


| Priority | Area | Risk | Notes |
|----------|------|------|--------|
| P0 | **Rate limiting** | Credential stuffing, refresh abuse | `/login` and `/refresh` are `permitAll`; no application-level throttling. Prefer gateway + optional bucket in auth-service. |
| P0 | **Secrets** | Forged tokens | `JWT_SECRET` / `REFRESH_SECRET` must be long random values in every non-dev environment; never commit real secrets. |
| P1 | **Account enumeration (login)** | Privacy / targeted attacks | Inactive account returns **403** with “Account is not active” — confirms the email exists. Prefer same generic outcome as bad password where acceptable. |
| P1 | **Timing enumeration (login)** | User discovery | Path “unknown email” returns before `passwordEncoder.matches`; “wrong password” runs bcrypt. Response times can differ. Mitigate with constant-time flow or artificial delay (careful with UX). |
| P1 | **Observability under attack** | Cost / noise | `ApiException` handler logs at **error** for expected 401/403 — brute force can flood logs. Downgrade or sample for auth failures. |
| P2 | **Swagger / Actuator** | Info disclosure | `/swagger-ui/**`, `/v3/api-docs/**`, `/actuator/**` are **permitAll**. Lock behind auth or disable in production profiles. |
| P2 | **Refresh token theft** | Session hijack | If a refresh JWT is stolen, attacker can refresh until logout/revocation. Mitigate with HTTPS only, short refresh TTL policy, optional reuse detection (revoke session on old-token reuse). |
| P2 | **Client-controlled `X-Device-Id`** | Session semantics | Device id is trusted for session reuse; acceptable if login still requires password, but document that it is not a second factor. |
| P3 | **Role / admin_type in tokens** | Stale privileges | Access JWT roles are fixed until expiry; role changes take effect after access token TTL. Document or add `perm_ver` / forced re-auth if required. |


**Fixed during this review**


- **Debug logging of refresh claims** (`System.out.println` of parsed claims) — removed; it could leak PII and session identifiers into stdout.


---


## Remediation planner


### Phase 1 — Quick wins (days)


1. **Remove any debug logging** of tokens, claims, or passwords (stdout, temporary logs). Use structured debug logs only behind a flag, never log full JWTs.
2. **Confirm HTTPS termination** in front of auth-service (gateway/load balancer); refuse mixed deployments for production.
3. **Environment checklist**: rotate `JWT_SECRET` and `REFRESH_SECRET` from dev defaults; ensure Config Server / env injects production values.
4. **Adjust login response** for inactive accounts: e.g. return **401** with the same body as invalid credentials, *or* document the accepted product trade-off if 403 is intentional.


### Phase 2 — Gateway and service controls (1–2 weeks)


1. **Rate limit** at API Gateway: per IP on `/login` and `/refresh`; stricter per-username/email where the gateway can derive it; optional CAPTCHA after thresholds.
2. **Optional**: add Bucket4j / similar in auth-service for defense in depth on the same paths.
3. **Production SecurityConfig**: restrict `swagger-ui`, `v3/api-docs`, and `actuator` to admin networks, basic auth, or disable entirely.
4. **Logging**: treat repeated 401 on `/login` as **warn** with sampling, not full stack traces at **error** for expected failures.


### Phase 3 — Hardening (backlog)


1. **Login timing**: unify code paths so “unknown user” and “wrong password” perform comparable work (e.g. dummy bcrypt on unknown user — discuss performance cost), or add bounded random delay.
2. **Refresh reuse policy**: on `findByIdAndRefreshTokenJtiAndActiveTrue` failure *with* valid JWT signature but stale `jti`, optionally revoke all sessions for that admin (detect token reuse after rotation).
3. **Monitoring**: alerts on spike of 401/403 from single IP / ASN; integrate with WAF if available.
4. **Role freshness**: if business requires immediate permission revocation, add claim version or shorten access TTL; document current behavior.


---


## What is already in good shape


- Refresh JWT verified with **separate** key; session row must match **`sid` + `jti`** and **active** state.
- Access parser rejects **`token_use: refresh`** when misused as Bearer (with access key).
- Password verification uses **BCrypt**; failed login does not distinguish unknown user vs bad password in the **message** (only timing differs).
- Stateless JWT + server-side session revocation for logout flows.


---


*This document is a planning aid; update checkboxes in your issue tracker as items ship.*



