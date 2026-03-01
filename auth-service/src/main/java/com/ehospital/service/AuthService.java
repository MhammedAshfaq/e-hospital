package com.ehospital.service;

import com.ehospital.domain.Role;
import com.ehospital.domain.User;
import com.ehospital.dto.AuthResponse;
import com.ehospital.dto.LoginRequest;
import com.ehospital.dto.RegisterRequest;
import com.ehospital.repository.RoleRepository;
import com.ehospital.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            return AuthResponse.builder()
                    .message("Email already exists")
                    .build();
        }

        String roleName = (request.getRoleName() != null && !request.getRoleName().isEmpty())
                ? request.getRoleName()
                : "SUPER_ADMIN";

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() -> new RuntimeException("Role not found: " + roleName));

        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .phone(request.getPhone())
                .tenantId(request.getTenantId())
                .branchId(request.getBranchId())
                .role(role)
                .isActive(true)
                .build();

        User savedUser = userRepository.save(user);

        return AuthResponse.builder()
                .userId(savedUser.getId())
                .email(savedUser.getEmail())
                .role(role.getName())
                .message("User registered successfully")
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElse(null);

        if (user == null) {
            return AuthResponse.builder()
                    .message("Invalid email or password")
                    .build();
        }

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            return AuthResponse.builder()
                    .message("Invalid email or password")
                    .build();
        }

        if (!user.getIsActive()) {
            return AuthResponse.builder()
                    .message("Account is deactivated")
                    .build();
        }

        return AuthResponse.builder()
                .userId(user.getId())
                .email(user.getEmail())
                .role(user.getRole().getName())
                .message("Login successful")
                .build();
    }
}
