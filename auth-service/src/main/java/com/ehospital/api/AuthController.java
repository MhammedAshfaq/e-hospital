package com.ehospital.api;

import java.util.List;
import java.util.UUID;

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
import com.ehospital.security.AuthenticatedPrincipal;
import com.ehospital.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.accepted().body(authService.forgotPassword(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        authService.logout(principal);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        authService.logoutAll(principal);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<SessionResponse>> sessions(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(authService.getSessions(principal));
    }

    @GetMapping("/rbac/roles")
    public ResponseEntity<List<RoleResponse>> roles() {
        return ResponseEntity.ok(authService.getRoles());
    }

    @GetMapping("/rbac/permissions")
    public ResponseEntity<List<PermissionResponse>> permissions() {
        return ResponseEntity.ok(authService.getPermissions());
    }

    @PutMapping("/rbac/admins/{adminId}/roles")
    public ResponseEntity<List<RoleResponse>> assignAdminRoles(
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable UUID adminId,
            @Valid @RequestBody AssignAdminRolesRequest request) {
        return ResponseEntity.ok(authService.assignAdminRoles(principal, adminId, request));
    }
}
