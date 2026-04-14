package com.ehospital.config;

import java.io.IOException;
import java.time.Instant;

import com.ehospital.dto.ApiEnvelope;
import com.ehospital.exception.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import com.ehospital.security.AuthEndpointRateLimitFilter;
import com.ehospital.security.HttpRequestLoggingFilter;
import com.ehospital.security.JwtAuthenticationFilter;
import com.ehospital.security.SessionDeviceValidationFilter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final SessionDeviceValidationFilter sessionDeviceValidationFilter;
    private final ObjectMapper objectMapper;
    @Value("${auth.security.public-docs-enabled:false}")
    private boolean publicDocsEnabled;
    @Value("${auth.security.public-actuator-enabled:false}")
    private boolean publicActuatorEnabled;

    @Bean
    public AuthEndpointRateLimitFilter authEndpointRateLimitFilter(
            @Value("${auth.rate-limit.enabled:true}") boolean enabled,
            @Value("${auth.rate-limit.requests-per-minute:5}") int requestsPerMinute,
            @Value("${auth.device.trust-forwarded-headers:false}") boolean trustForwardedHeaders) {
        return new AuthEndpointRateLimitFilter(enabled, requestsPerMinute, trustForwardedHeaders);
    }

    @Bean
    public HttpRequestLoggingFilter httpRequestLoggingFilter(
            @Value("${auth.http-request-logging.enabled:true}") boolean enabled,
            ObjectMapper objectMapper) {
        return new HttpRequestLoggingFilter(enabled, objectMapper);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            HttpRequestLoggingFilter httpRequestLoggingFilter,
            AuthEndpointRateLimitFilter authEndpointRateLimitFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> writeErrorResponse(
                                request,
                                response,
                                HttpStatus.UNAUTHORIZED,
                                "Authentication is required"))
                        .accessDeniedHandler((request, response, exception) -> writeErrorResponse(
                                request,
                                response,
                                HttpStatus.FORBIDDEN,
                                "Access denied")))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(
                            "/api/v1/auth/login",
                            "/api/v1/auth/refresh",
                            "/api/v1/auth/forgot-password",
                            "/api/v1/auth/reset-password")
                            .permitAll();
                    auth.requestMatchers("/actuator/health", "/actuator/health/**").permitAll();

                    if (publicActuatorEnabled) {
                        auth.requestMatchers("/actuator/**").permitAll();
                    }
                    if (publicDocsEnabled) {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }

                    auth.anyRequest().authenticated();
                })
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(sessionDeviceValidationFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(authEndpointRateLimitFilter, JwtAuthenticationFilter.class)
                .addFilterBefore(httpRequestLoggingFilter, AuthEndpointRateLimitFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private void writeErrorResponse(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ErrorResponse detail = ErrorResponse.builder()
                .timestamp(Instant.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .path(request.getRequestURI())
                .build();
        objectMapper.writeValue(
                response.getOutputStream(),
                ApiEnvelope.fail(status.value(), message, detail));
    }
}
