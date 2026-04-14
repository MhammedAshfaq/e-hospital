package com.ehospital.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.Parameters;

/**
 * OpenAPI: device headers for login and for bearer APIs.
 * <p>
 * At login, both {@code X-Device-Id} and {@code X-Device-Name} are required by the server.
 * On bearer routes, session validation enforces {@code X-Device-Id} against the session; send the same
 * device name as at login for consistent auditing and UI.
 * </p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Parameters({
        @Parameter(
                name = "X-Device-Id",
                in = ParameterIn.HEADER,
                description = "Stable client device identifier (login); on bearer calls must match the session bound at login",
                required = true,
                example = "a3f9b7c2d4e6f8019ab3cdef45678901"),
        @Parameter(
                name = "X-Device-Name",
                in = ParameterIn.HEADER,
                description = "Human-readable device name, e.g. Chrome on Windows",
                required = true,
                example = "Chrome on MacBook"),
        @Parameter(
                name = "X-Fcm-Token",
                in = ParameterIn.HEADER,
                description = "Optional FCM push token",
                required = false),
        @Parameter(
                name = "User-Agent",
                in = ParameterIn.HEADER,
                description = "Client user agent (optional; enable strict UA matching via config if needed)",
                required = false)
})
public @interface BearerDeviceHeaders {
}
