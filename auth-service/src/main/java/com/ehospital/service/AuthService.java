package com.ehospital.service;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ehospital.domain.Admin;
import com.ehospital.domain.Role;
import com.ehospital.domain.AdminRole;
import com.ehospital.domain.AuthSession;
import com.ehospital.domain.VerificationToken;
import com.ehospital.domain.enums.PrincipalType;
import com.ehospital.domain.enums.RoleTypes;
import com.ehospital.domain.enums.SessionScope;
import com.ehospital.domain.enums.UserStatus;
import com.ehospital.domain.enums.VerificationChannel;
import com.ehospital.domain.enums.VerificationStatus;
import com.ehospital.domain.enums.VerificationType;
import com.ehospital.dto.AssignAdminRolesRequest;
import com.ehospital.dto.AuthResponse;
import com.ehospital.dto.ChangePasswordRequest;
import com.ehospital.dto.ForgotPasswordRequest;
import com.ehospital.dto.ForgotPasswordResponse;
import com.ehospital.dto.LoginRequest;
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
public class AuthService {

        private static final SecureRandom SECURE_RANDOM = new SecureRandom();
        private static final String DUMMY_BCRYPT_HASH = "$2y$10$FB2UTVT9tUnG1.nGih7Z9ecMnfr/.8tnn1ekgQgrUpI1lf88XmbUS";

        private final PasswordEncoder passwordEncoder;
        private final AdminRepository adminRepository;
        private final AdminRoleRepository adminRoleRepository;
        private final AuthSessionRepository authSessionRepository;
        private final RoleRepository roleRepository;
        private final PermissionsRepository permissionsRepository;
        private final VerificationTokenRepository verificationTokenRepository;
        private final JwtService jwtService;
        private final AuthResponseMapper authResponseMapper;
        private final TokenHashService tokenHashService;

        @Value("${auth.password-reset-token-ttl-seconds:900}")
        private long passwordResetTokenTtlSeconds;

        @Transactional
        public AuthResponse login(LoginRequest request, DeviceContext deviceContext) {
                Admin admin = adminRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(request.getEmail())
                                .orElse(null);

                // Always run bcrypt verification to keep login timing similar for
                // unknown-email and wrong-password paths (reduces user enumeration).
                String passwordHash = DUMMY_BCRYPT_HASH;
                if (admin != null && admin.getPasswordHash() != null && !admin.getPasswordHash().isBlank()) {
                        passwordHash = admin.getPasswordHash();
                }

                boolean passwordMatched = passwordEncoder.matches(request.getPassword(), passwordHash);
                if (admin == null || admin.getStatus() != UserStatus.ACTIVE || !passwordMatched) {
                        throw new UnauthorizedException("Invalid credentials");
                }

                List<String> roles = loadRoles(admin.getId());
                UUID refreshJti = UUID.randomUUID();
                long refreshTtlSeconds = jwtService.getRefreshTokenTtlSeconds();
                LocalDateTime sessionExpiry = LocalDateTime.now().plusSeconds(refreshTtlSeconds);

                Optional<AuthSession> existing = Optional.empty();
                String deviceId = deviceContext.deviceId();
                if (deviceId != null && !deviceId.isBlank()) {
                        existing = authSessionRepository.findByAdminIdAndDeviceIdAndActiveTrue(admin.getId(), deviceId);
                }

                AuthSession session;
                if (existing.isPresent()) {
                        session = existing.get();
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
        public void logout(AuthenticatedPrincipal principal) {
                AuthSession session = authSessionRepository
                                .findByIdAndAdminIdAndActiveTrue(principal.getSessionId(), principal.getPrincipalId())
                                .orElseThrow(() -> new ResourceNotFoundException("Active session not found"));
                session.setActive(false);
                session.setRevokedAt(LocalDateTime.now());
                authSessionRepository.save(session);
        }

        @Transactional
        public void logoutAll(AuthenticatedPrincipal principal) {
                authSessionRepository.revokeAllActiveByAdminId(principal.getPrincipalId(), LocalDateTime.now());
        }

        @Transactional(readOnly = true)
        public List<SessionResponse> getSessions(AuthenticatedPrincipal principal) {
                return authSessionRepository.findByAdminIdAndActiveTrueOrderByCreatedAtDesc(principal.getPrincipalId())
                                .stream()
                                .map(session -> SessionResponse.builder()
                                                .sessionId(session.getId())
                                                .deviceId(session.getDeviceId())
                                                .deviceName(session.getDeviceName())
                                                .ipAddress(session.getIpAddress())
                                                .userAgent(session.getUserAgent())
                                                .expiresAt(session.getExpiresAt())
                                                .createdAt(session.getCreatedAt())
                                                .updatedAt(session.getUpdatedAt())
                                                .build())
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

        @Transactional
        public void changePassword(AuthenticatedPrincipal principal, ChangePasswordRequest request) {
                Admin admin = adminRepository.findByIdAndDeletedAtIsNull(principal.getPrincipalId())
                                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));

                if (!passwordEncoder.matches(request.getCurrentPassword(), admin.getPasswordHash())) {
                        throw new UnauthorizedException("Current password is incorrect");
                }

                admin.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
                adminRepository.save(admin);

                authSessionRepository.revokeAllActiveByAdminId(admin.getId(), LocalDateTime.now());
        }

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
        public List<RoleResponse> assignAdminRoles(
                        AuthenticatedPrincipal principal,
                        UUID adminId,
                        AssignAdminRolesRequest request) {
                requireRoleManagementAccess(principal);

                Admin targetAdmin = adminRepository.findByIdAndDeletedAtIsNull(adminId)
                                .orElseThrow(() -> new ResourceNotFoundException("Target admin not found"));

                List<Role> rolesToAssign = request.getRoles().stream()
                                .map(String::trim)
                                .map(String::toUpperCase)
                                .distinct()
                                .map(roleName -> {
                                        try {
                                                return RoleTypes.valueOf(roleName);
                                        } catch (IllegalArgumentException ex) {
                                                throw new BadRequestException("Unknown role: " + roleName);
                                        }
                                })
                                .map(roleType -> roleRepository.findByName(roleType)
                                                .orElseThrow(() -> new ResourceNotFoundException(
                                                                "Role not found: " + roleType.name())))
                                .sorted(Comparator.comparing(role -> role.getName().name()))
                                .toList();

                adminRoleRepository.deactivateAllByAdminId(targetAdmin.getId());

                for (Role role : rolesToAssign) {
                        AdminRole adminRole = adminRoleRepository
                                        .findByAdminIdAndRoleId(targetAdmin.getId(), role.getId())
                                        .map(existing -> {
                                                existing.setActive(true);
                                                return existing;
                                        })
                                        .orElseGet(() -> AdminRole.builder()
                                                        .adminId(targetAdmin.getId())
                                                        .roleId(role.getId())
                                                        .active(true)
                                                        .build());
                        adminRoleRepository.save(adminRole);
                }

                return rolesToAssign.stream()
                                .map(role -> RoleResponse.builder()
                                                .id(role.getId())
                                                .name(role.getName().name())
                                                .scope(role.getScope().name())
                                                .description(role.getDescription())
                                                .active(role.getActive())
                                                .build())
                                .toList();
        }

        private List<String> loadRoles(UUID adminId) {
                List<String> roles = adminRoleRepository.findActiveRoleNamesByAdminId(adminId)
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
