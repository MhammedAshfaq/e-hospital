package com.ehospital.api;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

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
import com.ehospital.exception.ErrorResponse;
import com.ehospital.security.AuthenticatedPrincipal;
import com.ehospital.service.AuthService;
import com.ehospital.web.CurrentDevice;
import com.ehospital.web.DeviceContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Admin Auth", description = "Admin authentication, sessions, password flows, and RBAC management")
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Admin login", description = "Authenticates an admin and creates a device-scoped session with access and refresh tokens.", responses = {
            @ApiResponse(responseCode = "200", description = "Login successful"),
            @ApiResponse(responseCode = "400", description = "Missing required device headers", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Invalid credentials", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Account not active", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    @Parameters({
            @Parameter(name = "X-Device-Id", in = ParameterIn.HEADER, description = "Stable client device identifier", required = true, example = "a3f9b7c2d4e6f8019ab3cdef45678901"),
            @Parameter(name = "X-Device-Name", in = ParameterIn.HEADER, description = "Human-readable device name, for example Chrome on Windows", required = true, example = "Chrome on MacBook"),
            @Parameter(name = "X-Fcm-Token", in = ParameterIn.HEADER, description = "Optional push notification token for the device", required = false),
            @Parameter(name = "User-Agent", in = ParameterIn.HEADER, description = "Client user agent header", required = false)
    })
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            @Parameter(hidden = true) @CurrentDevice(required = true) DeviceContext deviceContext) {
        return ResponseEntity.ok(authService.login(request, deviceContext));
    }

    @Operation(summary = "Refresh access token", description = "Rotates the refresh token for the current session and returns a new access token.")
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @Operation(summary = "Request password reset", description = "Creates a password reset verification token for the admin account.")
    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.accepted().body(authService.forgotPassword(request));
    }

    @Operation(summary = "Reset password", description = "Resets the password using a valid verification token.")
    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Change password", description = "Changes the authenticated admin password and revokes active sessions.", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
                    @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal, request);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Logout current device", description = "Revokes the current session only.", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        authService.logout(principal);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Logout all devices", description = "Revokes all active sessions for the authenticated admin.", security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        authService.logoutAll(principal);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List active sessions", description = "Returns all active device sessions for the authenticated admin.", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/sessions")
    public ResponseEntity<List<SessionResponse>> sessions(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(authService.getSessions(principal));
    }

    @Operation(summary = "List roles", description = "Returns active RBAC roles.")
    @GetMapping("/rbac/roles")
    public ResponseEntity<List<RoleResponse>> roles() {
        return ResponseEntity.ok(authService.getRoles());
    }

    @Operation(summary = "List permissions", description = "Returns available RBAC permissions.")
    @GetMapping("/rbac/permissions")
    public ResponseEntity<List<PermissionResponse>> permissions() {
        return ResponseEntity.ok(authService.getPermissions());
    }

    @Operation(summary = "Assign admin roles", description = "Assigns active roles to a target admin account.", security = @SecurityRequirement(name = "bearerAuth"))
    @PutMapping("/rbac/admins/{adminId}/roles")
    public ResponseEntity<List<RoleResponse>> assignAdminRoles(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
                    @PathVariable UUID adminId,
            @Valid @RequestBody AssignAdminRolesRequest request) {
        return ResponseEntity.ok(authService.assignAdminRoles(principal, adminId, request));
    }
}
