package com.ehospital.service;

import com.ehospital.dto.AuthResponse;
import com.ehospital.dto.LoginRequest;
import com.ehospital.dto.RegisterRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

        private final PasswordEncoder passwordEncoder;

        public void register(RegisterRequest request) {

        }

        public void login(LoginRequest request) {

        }
}
