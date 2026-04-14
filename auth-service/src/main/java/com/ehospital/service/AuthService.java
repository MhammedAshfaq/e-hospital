package com.ehospital.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ehospital.domain.Admin;
import com.ehospital.domain.AdminAuditLog;
import com.ehospital.domain.AdminRole;
import com.ehospital.domain.AuthSession;
import com.ehospital.domain.Role;
import com.ehospital.domain.VerificationToken;
import com.ehospital.domain.enums.AdminAuditAction;
import com.ehospital.domain.enums.PrincipalType;
import com.ehospital.domain.enums.RoleTypes;
import com.ehospital.domain.enums.SessionScope;
import com.ehospital.domain.enums.UserStatus;
import com.ehospital.domain.enums.VerificationChannel;
import com.ehospital.domain.enums.VerificationStatus;
import com.ehospital.domain.enums.VerificationType;
import com.ehospital.dto.AssignAdminRolesRequest;
import com.ehospital.dto.AuthResponse;
import com.ehospital.dto.ForgotPasswordRequest;
import com.ehospital.dto.ForgotPasswordResponse;
import com.ehospital.dto.LoginRequest;
import com.ehospital.dto.LogoutResponse;
import com.ehospital.dto.PermissionResponse;
import com.ehospital.dto.RefreshTokenRequest;
import com.ehospital.dto.ResetPasswordRequest;
import com.ehospital.dto.RoleResponse;
import com.ehospital.dto.SessionResponse;
import com.ehospital.exception.ApiException;
import com.ehospital.exception.BadRequestException;
import com.ehospital.exception.ResourceNotFoundException;
import com.ehospital.exception.UnauthorizedException;
import com.ehospital.mapper.AuthResponseMapper;
import com.ehospital.mapper.LogoutResponseMapper;
import com.ehospital.mapper.SessionResponseMapper;
import com.ehospital.repository.AdminAuditLogRepository;
import com.ehospital.repository.AdminRepository;
import com.ehospital.repository.AdminRoleRepository;
import com.ehospital.repository.AuthSessionRepository;
import com.ehospital.repository.PermissionsRepository;
import com.ehospital.repository.RoleRepository;
import com.ehospital.repository.VerificationTokenRepository;
import com.ehospital.security.AuthenticatedPrincipal;
import com.ehospital.security.JwtService;

import io.jsonwebtoken.JwtException;
import com.ehospital.security.TokenHashService;
import com.ehospital.web.DeviceContext;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService implements RbacCatalogService {

        /**
         * Fixed BCrypt hash (cost 10) so unknown-email login performs comparable work
         * to password verification.
         */
        private static final String DUMMY_BCRYPT_HASH = "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";

        private static final SecureRandom SECURE_RANDOM = new SecureRandom();

        private final PasswordEncoder passwordEncoder;
        private final AdminRepository adminRepository;
        private final AdminRoleRepository adminRoleRepository;
        private final AuthSessionRepository authSessionRepository;
        private final RoleRepository roleRepository;
        private final PermissionsRepository permissionsRepository;
        private final VerificationTokenRepository verificationTokenRepository;
        private final JwtService jwtService;
        private final AuthResponseMapper authResponseMapper;
        private final LogoutResponseMapper logoutResponseMapper;
        private final SessionResponseMapper sessionResponseMapper;
        private final TokenHashService tokenHashService;
        private final AdminAuditLogRepository adminAuditLogRepository;

        @Value("${auth.password-reset-token-ttl-seconds:900}")
        private long passwordResetTokenTtlSeconds;

        @Transactional
        public AuthResponse login(LoginRequest request, DeviceContext deviceContext) {
                Optional<Admin> adminOpt = adminRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(request.getEmail());
                if (adminOpt.isEmpty()) {
                        passwordEncoder.matches(request.getPassword(), DUMMY_BCRYPT_HASH);
                        throw new UnauthorizedException("Invalid credentials");
                }
                Admin admin = adminOpt.get();

                if (admin.getStatus() != UserStatus.ACTIVE) {
                        passwordEncoder.matches(request.getPassword(), admin.getPasswordHash());
                        throw new UnauthorizedException("Invalid credentials");
                }

                if (!passwordEncoder.matches(request.getPassword(), admin.getPasswordHash())) {
                        throw new UnauthorizedException("Invalid credentials");
                }

                List<String> roles = loadRoles(admin.getId());
                UUID refreshJti = UUID.randomUUID();
                long refreshTtlSeconds = jwtService.getRefreshTokenTtlSeconds();
                LocalDateTime sessionExpiry = LocalDateTime.now().plusSeconds(refreshTtlSeconds);

                String deviceId = deviceContext.deviceId();
                List<AuthSession> sameDeviceSessions = List.of();
                if (deviceId != null && !deviceId.isBlank()) {
                        sameDeviceSessions = authSessionRepository
                                        .findByAdminIdAndDeviceIdAndActiveTrueOrderByUpdatedAtDesc(admin.getId(),
                                                        deviceId);
                }

                AuthSession session;
                if (!sameDeviceSessions.isEmpty()) {
                        session = sameDeviceSessions.getFirst();
                        LocalDateTime now = LocalDateTime.now();
                        for (int i = 1; i < sameDeviceSessions.size(); i++) {
                                AuthSession duplicate = sameDeviceSessions.get(i);
                                duplicate.setActive(false);
                                duplicate.setRevokedAt(now);
                                authSessionRepository.save(duplicate);
                        }
                        session.setDeviceName(deviceContext.deviceName());
                        session.setIpAddress(deviceContext.ipAddress());
                        session.setUserAgent(deviceContext.userAgent());
                        session.setFcmToken(deviceContext.fcmToken());
                        session.setRefreshTokenJti(refreshJti.toString());
                        session.setExpiresAt(sessionExpiry);
                        session.setActive(true);
                        session.setRevokedAt(null);
                } else {
                        session = AuthSession.builder()
                                        .adminId(admin.getId())
                                        .scope(SessionScope.PLATFORM)
                                        .refreshTokenJti(refreshJti.toString())
                                        .deviceId(deviceContext.deviceId())
                                        .deviceName(deviceContext.deviceName())
                                        .ipAddress(deviceContext.ipAddress())
                                        .userAgent(deviceContext.userAgent())
                                        .fcmToken(deviceContext.fcmToken())
                                        .expiresAt(sessionExpiry)
                                        .build();
                }

                session = authSessionRepository.save(session);

                String accessToken = jwtService.generateAccessToken(
                                admin.getId(),
                                RoleTypes.PLATFORM_ADMIN.name(),
                                session.getId(),
                                admin.getEmail(),
                                null,
                                roles);
                String refreshTokenJwt = jwtService.generateRefreshToken(
                                admin.getId(), RoleTypes.PLATFORM_ADMIN.name(), session.getId(), admin.getEmail(),
                                refreshJti.toString());

                admin.setLastLoginAt(LocalDateTime.now());
                admin.setLastLoginIp(deviceContext.ipAddress());
                admin.setLastLoginDevice(deviceContext.deviceName());
                adminRepository.save(admin);

                // TODO: Cache the admin session
                // TODO: Trigger admin login background job

                return authResponseMapper.toAuthResponse(
                                admin, session, roles, RoleTypes.PLATFORM_ADMIN.name(), accessToken, refreshTokenJwt);
        }

        @Transactional
        public AuthResponse refresh(RefreshTokenRequest request) {
                JwtService.RefreshTokenClaims claims;
                try {
                        claims = jwtService.parseRefreshToken(request.getRefreshToken());
                } catch (JwtException ex) {
                        throw new UnauthorizedException("Invalid refresh token");
                }

                Optional<AuthSession> sessionMatch = authSessionRepository
                                .findByIdAndRefreshTokenJtiAndActiveTrue(claims.sessionId(), claims.jti());
                if (sessionMatch.isEmpty()) {
                        authSessionRepository.findById(claims.sessionId()).ifPresent(session -> {
                                if (Boolean.TRUE.equals(session.getActive())
                                                && session.getRefreshTokenJti() != null
                                                && !session.getRefreshTokenJti().equals(claims.jti())) {
                                        authSessionRepository.revokeAllActiveByAdminId(
                                                        session.getAdminId(), LocalDateTime.now());
                                }
                        });
                        throw new UnauthorizedException("Invalid or expired refresh token");
                }
                AuthSession session = sessionMatch.get();

                if (!session.getAdminId().equals(claims.principalId())) {
                        throw new UnauthorizedException("Invalid refresh token");
                }

                if (session.getRevokedAt() != null || session.getExpiresAt().isBefore(LocalDateTime.now())) {
                        session.setActive(false);
                        session.setRevokedAt(LocalDateTime.now());
                        authSessionRepository.save(session);
                        throw new UnauthorizedException("Refresh token expired or revoked");
                }

                Admin admin = adminRepository.findById(session.getAdminId())
                                .orElseThrow(() -> new UnauthorizedException("Admin not found"));

                if (admin.getDeletedAt() != null || admin.getStatus() != UserStatus.ACTIVE) {
                        session.setActive(false);
                        session.setRevokedAt(LocalDateTime.now());
                        authSessionRepository.save(session);
                        throw new UnauthorizedException("Invalid or expired refresh token");
                }

                List<String> roles = loadRoles(admin.getId());
                UUID nextJti = UUID.randomUUID();
                long refreshTtlSeconds = jwtService.getRefreshTokenTtlSeconds();
                session.setRefreshTokenJti(nextJti.toString());
                session.setExpiresAt(LocalDateTime.now().plusSeconds(refreshTtlSeconds));
                authSessionRepository.save(session);

                String accessToken = jwtService.generateAccessToken(
                                admin.getId(),
                                RoleTypes.PLATFORM_ADMIN.name(),
                                session.getId(),
                                admin.getEmail(),
                                null,
                                roles);
                String refreshTokenJwt = jwtService.generateRefreshToken(
                                admin.getId(), RoleTypes.PLATFORM_ADMIN.name(), session.getId(), admin.getEmail(),
                                nextJti.toString());

                return authResponseMapper.toAuthResponse(
                                admin, session, roles, RoleTypes.PLATFORM_ADMIN.name(), accessToken, refreshTokenJwt);
        }

        @Transactional
        public LogoutResponse logout(AuthenticatedPrincipal principal) {
                AuthSession session = authSessionRepository
                                .findByIdAndAdminIdAndActiveTrue(principal.getSessionId(), principal.getPrincipalId())
                                .orElseThrow(() -> new ResourceNotFoundException("Active session not found"));
                LogoutResponse response = logoutResponseMapper.toLogoutResponse(principal, session);
                session.setActive(false);
                session.setRevokedAt(LocalDateTime.now());
                authSessionRepository.save(session);
                return response;
        }

        /**
         * Revokes <strong>all</strong> active sessions for this admin across every
         * device (single bulk update).
         */
        @Transactional
        public void logoutAll(AuthenticatedPrincipal principal) {
                authSessionRepository.revokeAllActiveByAdminId(principal.getPrincipalId(), LocalDateTime.now());
        }

        @Transactional(readOnly = true)
        public List<SessionResponse> getSessions(AuthenticatedPrincipal principal) {
                return authSessionRepository.findByAdminIdAndActiveTrueOrderByCreatedAtDesc(principal.getPrincipalId())
                                .stream()
                                .map(sessionResponseMapper::toSessionResponse)
                                .toList();
        }

        @Transactional
        public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
                Admin admin = adminRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(request.getEmail()).orElse(null);
                if (admin == null || admin.getStatus() == UserStatus.DELETED) {
                        return ForgotPasswordResponse.builder()
                                        .message("If the account exists, a reset instruction will be generated.")
                                        .build();
                }

                verificationTokenRepository.markAllPendingByPrincipalAndType(
                                PrincipalType.PLATFORM,
                                admin.getId(),
                                VerificationType.PASSWORD_RESET,
                                VerificationStatus.CANCELLED,
                                LocalDateTime.now());

                String plainToken = generateOpaqueToken();
                VerificationToken resetToken = VerificationToken.builder()
                                .principalType(PrincipalType.PLATFORM)
                                .principalId(admin.getId())
                                .verificationType(VerificationType.PASSWORD_RESET)
                                .channel(VerificationChannel.EMAIL)
                                .targetValue(admin.getEmail())
                                .tokenHash(tokenHashService.hash(plainToken))
                                .expiresAt(LocalDateTime.now().plusSeconds(passwordResetTokenTtlSeconds))
                                .build();
                verificationTokenRepository.save(resetToken);

                return ForgotPasswordResponse.builder()
                                .message("If the account exists, a reset instruction will be generated.")
                                .resetToken(plainToken)
                                .build();
        }

        @Transactional
        public void resetPassword(ResetPasswordRequest request) {
                VerificationToken resetToken = verificationTokenRepository
                                .findByTokenHash(tokenHashService.hash(request.getToken()))
                                .orElseThrow(() -> new BadRequestException("Invalid or expired reset token"));

                if (resetToken.getVerificationType() != VerificationType.PASSWORD_RESET
                                || resetToken.getPrincipalType() != PrincipalType.PLATFORM
                                || resetToken.getStatus() != VerificationStatus.PENDING
                                || resetToken.getUsedAt() != null
                                || resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
                        throw new BadRequestException("Invalid or expired reset token");
                }

                Admin admin = adminRepository.findByIdAndDeletedAtIsNull(resetToken.getPrincipalId())
                                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));

                admin.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
                adminRepository.save(admin);

                resetToken.setStatus(VerificationStatus.USED);
                resetToken.setUsedAt(LocalDateTime.now());
                verificationTokenRepository.save(resetToken);
                authSessionRepository.revokeAllActiveByAdminId(admin.getId(), LocalDateTime.now());
        }

        @Override
        @Transactional(readOnly = true)
        public List<RoleResponse> getRoles() {
                return roleRepository.findByActiveTrueOrderByNameAsc()
                                .stream()
                                .map(role -> RoleResponse.builder()
                                                .id(role.getId())
                                                .name(role.getName().name())
                                                .scope(role.getScope().name())
                                                .description(role.getDescription())
                                                .active(role.getActive())
                                                .build())
                                .toList();
        }

        @Override
        @Transactional(readOnly = true)
        public List<PermissionResponse> getPermissions() {
                return permissionsRepository.findAllByOrderByCodeAsc()
                                .stream()
                                .map(permission -> PermissionResponse.builder()
                                                .id(permission.getId())
                                                .code(permission.getCode())
                                                .description(permission.getDescription())
                                                .scope(permission.getScope().name())
                                                .build())
                                .toList();
        }

        @Transactional
        public RoleResponse assignAdminRoles(
                        AuthenticatedPrincipal principal,
                        UUID adminId,
                        AssignAdminRolesRequest request,
                        DeviceContext deviceContext) {
                requireRoleManagementAccess(principal);

                Admin targetAdmin = adminRepository.findByIdAndDeletedAtIsNull(adminId)
                                .orElseThrow(() -> new ResourceNotFoundException("Target admin not found"));

                List<RoleTypes> previousRole = adminRoleRepository
                                .findAllActiveRoleNamesByAdminId(targetAdmin.getId());
                if (previousRole.contains(RoleTypes.PLATFORM_ADMIN)) {
                        throw new ApiException(
                                        HttpStatus.FORBIDDEN,
                                        "Roles for platform administrators cannot be changed through this API");
                }

                RoleTypes currentRole = RoleTypes.valueOf(request.getRole().trim().toUpperCase());

                Set<RoleTypes> previousSet = previousRole.isEmpty()
                                ? EnumSet.noneOf(RoleTypes.class)
                                : EnumSet.copyOf(previousRole);
                Set<RoleTypes> currentSet = EnumSet.of(currentRole);
                if (previousSet.equals(currentSet)) {
                        throw new BadRequestException("The admin already has this role");
                }

                Role roleEntity = roleRepository
                                .findByName(currentRole)
                                .orElseThrow(() -> new ResourceNotFoundException("Role not found: "
                                                + currentRole.name()));

                adminRoleRepository.deactivateAllByAdminId(targetAdmin.getId());

                AdminRole adminRole = adminRoleRepository
                                .findByAdminIdAndRoleId(targetAdmin.getId(), roleEntity.getId())
                                .map(existing -> {
                                        existing.setActive(true);
                                        return existing;
                                })
                                .orElseGet(
                                                () -> AdminRole.builder()
                                                                .adminId(targetAdmin.getId())
                                                                .roleId(roleEntity.getId())
                                                                .active(true)
                                                                .build());
                adminRoleRepository.save(adminRole);

                Map<String, Object> metadata = new LinkedHashMap<>();
                String previousRolesString = previousRole.stream()
                                .map(RoleTypes::name)
                                .sorted()
                                .collect(Collectors.joining(","));
                metadata.put("previousRoles", previousRolesString);
                metadata.put("newRole", currentRole.name());
                metadata.putAll(buildRoleAuditMetadata(deviceContext));

                // TODO: Send Push notification to target admin

                AdminAuditLog auditRow = new AdminAuditLog();
                auditRow.setActorAdminId(principal.getPrincipalId());
                auditRow.setTargetAdminId(targetAdmin.getId());
                auditRow.setAction(AdminAuditAction.TARGET_ADMIN_ROLE_SET);
                auditRow.setDescription(
                                "Admin " + targetAdmin.getEmail() + " role updated to " + currentRole.name());
                auditRow.setIpAddress(deviceContext != null ? deviceContext.ipAddress() : null);
                auditRow.setUserAgent(deviceContext != null ? deviceContext.userAgent() : null);
                auditRow.setMetadata(metadata.isEmpty() ? null : metadata);

                adminAuditLogRepository.save(auditRow);

                return RoleResponse.builder()
                                .id(roleEntity.getId())
                                .name(roleEntity.getName().name())
                                .scope(roleEntity.getScope().name())
                                .description(roleEntity.getDescription())
                                .active(roleEntity.getActive())
                                .build();
        }

        private static Map<String, Object> buildRoleAuditMetadata(DeviceContext deviceContext) {
                if (deviceContext == null) {
                        return Map.of();
                }
                Map<String, Object> meta = new LinkedHashMap<>();
                if (deviceContext.deviceId() != null && !deviceContext.deviceId().isBlank()) {
                        meta.put("deviceId", deviceContext.deviceId());
                }
                if (deviceContext.deviceName() != null && !deviceContext.deviceName().isBlank()) {
                        meta.put("deviceName", deviceContext.deviceName());
                }
                return meta;
        }

        private List<String> loadRoles(UUID adminId) {
                List<String> roles = adminRoleRepository.findAllActiveRoleNamesByAdminId(adminId)
                                .stream()
                                .map(RoleTypes::name)
                                .toList();
                if (roles.isEmpty()) {
                        throw new ApiException(HttpStatus.FORBIDDEN, "No active roles assigned");
                }
                return roles;
        }

        private void requireRoleManagementAccess(AuthenticatedPrincipal principal) {
                if (principal == null || principal.getRoles() == null) {
                        throw new ApiException(HttpStatus.FORBIDDEN, "Access denied");
                }

                boolean allowed = principal.getRoles().contains(RoleTypes.PLATFORM_ADMIN.name())
                                || principal.getRoles().contains(RoleTypes.SUB_ADMIN.name());

                if (!allowed) {
                        throw new ApiException(HttpStatus.FORBIDDEN, "Access denied");
                }
        }

        private String generateOpaqueToken() {
                byte[] randomBytes = new byte[48];
                SECURE_RANDOM.nextBytes(randomBytes);
                return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
        }
}
