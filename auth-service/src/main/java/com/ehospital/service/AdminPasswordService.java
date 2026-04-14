package com.ehospital.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ehospital.domain.Admin;
import com.ehospital.domain.AdminAuditLog;
import com.ehospital.domain.AdminPasswordHistory;
import com.ehospital.domain.enums.AdminAuditAction;
import com.ehospital.domain.enums.PasswordChangeReason;
import com.ehospital.dto.ChangePasswordRequest;
import com.ehospital.dto.ChangePasswordResponse;
import com.ehospital.exception.BadRequestException;
import com.ehospital.mapper.ChangePasswordResponseMapper;
import com.ehospital.exception.ResourceNotFoundException;
import com.ehospital.exception.UnauthorizedException;
import com.ehospital.repository.AdminAuditLogRepository;
import com.ehospital.repository.AdminPasswordHistoryRepository;
import com.ehospital.repository.AdminRepository;
import com.ehospital.repository.AuthSessionRepository;
import com.ehospital.security.AuthenticatedPrincipal;
import com.ehospital.web.DeviceContext;

/**
 * Self-service password change with BCrypt history, session revocation, and audit.
 * <p>
 * Security: raw passwords are never persisted or logged; only {@link PasswordEncoder} hashes are stored.
 */
@Service
public class AdminPasswordService {

    private final AdminRepository adminRepository;
    private final AdminPasswordHistoryRepository passwordHistoryRepository;
    private final AdminAuditLogRepository auditLogRepository;
    private final AuthSessionRepository authSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final ChangePasswordResponseMapper changePasswordResponseMapper;

    public AdminPasswordService(
            AdminRepository adminRepository,
            AdminPasswordHistoryRepository passwordHistoryRepository,
            AdminAuditLogRepository auditLogRepository,
            AuthSessionRepository authSessionRepository,
            PasswordEncoder passwordEncoder,
            ChangePasswordResponseMapper changePasswordResponseMapper) {
        this.adminRepository = adminRepository;
        this.passwordHistoryRepository = passwordHistoryRepository;
        this.auditLogRepository = auditLogRepository;
        this.authSessionRepository = authSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.changePasswordResponseMapper = changePasswordResponseMapper;
    }

    /**
     * Self-service password change: validates current password, rejects reuse of current or last 3 history
     * hashes, archives the previous hash, updates password hash and password-changed timestamp, revokes all
     * sessions, and writes an audit row.
     */
    @Transactional
    public ChangePasswordResponse changePassword(
            AuthenticatedPrincipal principal,
            ChangePasswordRequest request,
            DeviceContext deviceContext) {

        UUID adminId = principal.getPrincipalId();
        Admin admin = adminRepository.findByIdAndDeletedAtIsNull(adminId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), admin.getPasswordHash())) {
            throw new UnauthorizedException("Current password is incorrect");
        }

        if (passwordEncoder.matches(request.getNewPassword(), admin.getPasswordHash())) {
            throw new BadRequestException("New password must be different from your current password");
        }

        List<AdminPasswordHistory> recentHistory =
                passwordHistoryRepository.findTop3ByAdminIdOrderByCreatedAtDesc(adminId);
        for (AdminPasswordHistory row : recentHistory) {
            if (passwordEncoder.matches(request.getNewPassword(), row.getPasswordHash())) {
                throw new BadRequestException("New password cannot match one of your last 3 passwords");
            }
        }

        String previousHash = admin.getPasswordHash();

        AdminPasswordHistory historyRow = new AdminPasswordHistory();
        historyRow.setAdminId(adminId);
        historyRow.setPasswordHash(previousHash);
        historyRow.setCreatedBy(adminId);
        historyRow.setChangeReason(PasswordChangeReason.SELF_SERVICE_PASSWORD_CHANGE);
        passwordHistoryRepository.save(historyRow);

        admin.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        admin.setPasswordChangedAt(Instant.now());
        adminRepository.save(admin);

        authSessionRepository.revokeAllActiveByAdminId(admin.getId(), LocalDateTime.now());

        Map<String, Object> metadata = buildAuditMetadata(deviceContext);
        AdminAuditLog auditRow = new AdminAuditLog();
        auditRow.setActorAdminId(adminId);
        auditRow.setTargetAdminId(adminId);
        auditRow.setAction(AdminAuditAction.PASSWORD_CHANGED_SELF_SERVICE);
        auditRow.setDescription("Password changed via self-service; all sessions revoked.");
        auditRow.setIpAddress(deviceContext != null ? deviceContext.ipAddress() : null);
        auditRow.setUserAgent(deviceContext != null ? deviceContext.userAgent() : null);
        auditRow.setMetadata(metadata.isEmpty() ? null : metadata);
        auditLogRepository.save(auditRow);

        return changePasswordResponseMapper.toChangePasswordResponse(admin);
    }

    /**
     * Non-sensitive client context for audit (never passwords or tokens).
     */
    private static Map<String, Object> buildAuditMetadata(DeviceContext deviceContext) {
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
}
