package com.ehospital.api;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.ehospital.annotation.BearerDeviceHeaders;
import com.ehospital.dto.ApiEnvelope;
import com.ehospital.dto.AssignAdminRolesRequest;
import com.ehospital.dto.AuthResponse;
import com.ehospital.dto.ChangePasswordRequest;
import com.ehospital.dto.ChangePasswordResponse;
import com.ehospital.dto.ForgotPasswordRequest;
import com.ehospital.dto.ForgotPasswordResponse;
import com.ehospital.dto.LoginRequest;
import com.ehospital.dto.LogoutResponse;
import com.ehospital.dto.PermissionResponse;
import com.ehospital.dto.RefreshTokenRequest;
import com.ehospital.dto.ResetPasswordRequest;
import com.ehospital.dto.RoleResponse;
import com.ehospital.dto.SessionResponse;
import com.ehospital.exception.ErrorResponse;
import com.ehospital.security.AuthenticatedPrincipal;
import com.ehospital.service.AdminPasswordService;
import com.ehospital.service.AuthService;
import com.ehospital.service.RbacCatalogService;
import com.ehospital.web.ApiSuccessMessage;
import com.ehospital.web.CurrentDevice;
import com.ehospital.web.DeviceContext;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Admin Auth", description = "Admin authentication, sessions, password flows, and RBAC management")
public class AuthController {

        private final AuthService authService;
        private final RbacCatalogService rbacCatalog;
        private final AdminPasswordService adminPasswordService;

        public AuthController(
                        AuthService authService,
                        RbacCatalogService rbacCatalog,
                        AdminPasswordService adminPasswordService) {
                this.authService = authService;
                this.rbacCatalog = rbacCatalog;
                this.adminPasswordService = adminPasswordService;
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Login successful")
        @Operation(summary = "Admin login", description = "Authenticates an admin and creates a device-scoped session with access and refresh tokens. "
                        + "Success JSON is wrapped in ApiEnvelope (success, status, message, data).", responses = {
                                        @ApiResponse(responseCode = "200", description = "Login successful"),
                                        @ApiResponse(responseCode = "400", description = "Missing required device headers", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "401", description = "Invalid credentials", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "403", description = "Account not active", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @PostMapping("/login")
        public ResponseEntity<AuthResponse> login(
                        @Valid @RequestBody LoginRequest request,
                        @Parameter(hidden = true) @CurrentDevice(required = true) DeviceContext deviceContext) {
                return ResponseEntity.ok(authService.login(request, deviceContext));
        }

        @ApiSuccessMessage("Token refreshed successfully")
        @Operation(summary = "Refresh access token", description = "Rotates the refresh token for the current session and returns a new access token.")
        @PostMapping("/refresh")
        public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
                return ResponseEntity.ok(authService.refresh(request));
        }

        @ApiSuccessMessage("If the account exists, reset instructions will be processed.")
        @Operation(summary = "Request password reset", description = "Creates a password reset verification token for the admin account.")
        @PostMapping("/forgot-password")
        public ResponseEntity<ForgotPasswordResponse> forgotPassword(
                        @Valid @RequestBody ForgotPasswordRequest request) {
                return ResponseEntity.accepted().body(authService.forgotPassword(request));
        }

        @ApiSuccessMessage("Password has been reset successfully. Please sign in with your new password.")
        @Operation(summary = "Reset password", description = "Resets the password using a valid verification token.")
        @PostMapping("/reset-password")
        public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
                authService.resetPassword(request);
                return ResponseEntity.noContent().build();
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Password updated successfully")
        @Operation(summary = "Change password", description = "Changes the password for the authenticated admin. "
                        + "Send `Authorization: Bearer <access_token>` and `X-Device-Id` matching the session. "
                        + "On success, **all** sessions are revoked (including the current one); the response includes a message and basic admin info (no password hashes) — the client must sign in again.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "Password updated; response body includes message and admin summary", content = @Content(schema = @Schema(implementation = ChangePasswordResponse.class))),
                                        @ApiResponse(responseCode = "400", description = "Validation error (e.g. blank fields)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "401", description = "Wrong current password, invalid/expired JWT, missing X-Device-Id, or device/session mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "404", description = "Admin not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @PostMapping("/change-password")
        public ResponseEntity<ChangePasswordResponse> changePassword(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
                        @Valid @RequestBody ChangePasswordRequest request,
                        @Parameter(hidden = true) @CurrentDevice(required = true) DeviceContext deviceContext) {
                return ResponseEntity.ok(adminPasswordService.changePassword(principal, request, deviceContext));
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Signed out from this device successfully")
        @Operation(summary = "Logout current device", description = "Revokes the current session only. Requires Bearer token and matching X-Device-Id. "
                        + "Returns a confirmation message with user id, email, and the device info for the revoked session.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "Session revoked; response includes message and user/device summary", content = @Content(schema = @Schema(implementation = LogoutResponse.class))),
                                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "404", description = "Active session not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @PostMapping("/logout")
        public ResponseEntity<LogoutResponse> logout(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
                return ResponseEntity.ok(authService.logout(principal));
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("All active sessions have been revoked for your account. Please sign in again on each device.")
        @Operation(summary = "Logout all devices", description = "Revokes all active sessions for the authenticated admin. Requires Bearer token and matching X-Device-Id. "
                        + "Returns ApiEnvelope with message and null data.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "All sessions revoked", content = @Content(schema = @Schema(implementation = ApiEnvelope.class))),
                                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @PostMapping("/logout-all")
        public ResponseEntity<Void> logoutAll(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
                authService.logoutAll(principal);
                return ResponseEntity.ok().build();
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Active sessions retrieved")
        @Operation(summary = "List active sessions", description = "Returns all active device sessions for the authenticated admin. Requires Bearer token and matching X-Device-Id.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                        @ApiResponse(responseCode = "200", description = "List of sessions"),
                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
        })
        @GetMapping("/sessions")
        public ResponseEntity<List<SessionResponse>> sessions(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
                return ResponseEntity.ok(authService.getSessions(principal));
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Roles retrieved")
        @Operation(summary = "List roles", description = "Returns active RBAC roles for reference (e.g. when assigning roles). "
                        + "Requires Bearer token and X-Device-Id matching the session.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "List of roles"),
                                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @GetMapping("/rbac/roles")
        public ResponseEntity<List<RoleResponse>> roles(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
                return ResponseEntity.ok(rbacCatalog.getRoles());
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Permissions retrieved")
        @Operation(summary = "List permissions", description = "Returns available RBAC permissions. "
                        + "Requires Bearer token and X-Device-Id matching the session.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "List of permissions"),
                                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @GetMapping("/rbac/permissions")
        public ResponseEntity<List<PermissionResponse>> permissions(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal) {
                return ResponseEntity.ok(rbacCatalog.getPermissions());
        }

        @BearerDeviceHeaders
        @ApiSuccessMessage("Admin role updated successfully")
        @Operation(summary = "Set target admin role", description = "Sets the target admin to exactly one active role (all other role links are deactivated). "
                        + "Cannot assign PLATFORM_ADMIN or change roles for an admin who currently has PLATFORM_ADMIN. "
                        + "If the admin already has only this role, the request fails. Requires Bearer token and matching X-Device-Id.", security = @SecurityRequirement(name = "bearerAuth"), responses = {
                                        @ApiResponse(responseCode = "200", description = "Updated role"),
                                        @ApiResponse(responseCode = "400", description = "Unknown role, PLATFORM_ADMIN not allowed, or no-op (admin already has this role)", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "401", description = "Invalid token, session, or device mismatch", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "403", description = "Caller lacks permission, or target is a platform administrator", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
                                        @ApiResponse(responseCode = "404", description = "Admin or role not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
                        })
        @PutMapping("/rbac/admins/{adminId}/roles")
        @PreAuthorize("hasAnyRole('PLATFORM_ADMIN','SUB_ADMIN')")
        public ResponseEntity<RoleResponse> assignAdminRoles(
                        @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedPrincipal principal,
                        @PathVariable UUID adminId,
                        @Valid @RequestBody AssignAdminRolesRequest request,
                        @Parameter(hidden = true) @CurrentDevice(required = true) DeviceContext deviceContext) {
                return ResponseEntity.ok(authService.assignAdminRoles(principal, adminId, request, deviceContext));
        }
}
