package com.ehospital.web;

import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractJacksonHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.AbstractJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import com.ehospital.dto.ApiEnvelope;

import jakarta.servlet.http.HttpServletResponse;

/**
 * Global response handler: wraps JSON controller return values in {@link ApiEnvelope} with
 * {@code success}, {@code status}, {@code message}, and {@code data}.
 * <p>
 * Skips Swagger/OpenAPI and actuator paths. Skips bodies that are already {@link ApiEnvelope}.
 * Per-route summary text: {@link ApiSuccessMessage} on the handler method (defaults to {@value #DEFAULT_MESSAGE}).
 */
@ControllerAdvice
public class GlobalResponseHandler implements ResponseBodyAdvice<Object> {

    static final String DEFAULT_MESSAGE = "Success";

    @Override
    public boolean supports(
            @NonNull MethodParameter returnType,
            @NonNull Class<? extends HttpMessageConverter<?>> converterType) {
        // Spring Boot 4+ uses Jackson 3 JSON via JacksonJsonHttpMessageConverter (extends
        // AbstractJacksonHttpMessageConverter). Jackson 2 uses MappingJackson2HttpMessageConverter
        // (extends AbstractJackson2HttpMessageConverter). Both must match or the body is not wrapped.
        return AbstractJacksonHttpMessageConverter.class.isAssignableFrom(converterType)
                || AbstractJackson2HttpMessageConverter.class.isAssignableFrom(converterType);
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            @NonNull MethodParameter returnType,
            @NonNull MediaType selectedContentType,
            @NonNull Class<? extends HttpMessageConverter<?>> selectedConverter,
            @NonNull ServerHttpRequest request,
            @NonNull ServerHttpResponse response) {

        String path = request.getURI().getPath();
        if (path != null
                && (path.startsWith("/v3/api-docs")
                        || path.startsWith("/swagger-ui")
                        || path.startsWith("/swagger-ui.html")
                        || path.startsWith("/actuator"))) {
            return body;
        }

        if (body instanceof ApiEnvelope) {
            return body;
        }

        int status = resolveHttpStatus(response);
        String message = DEFAULT_MESSAGE;
        if (returnType.getMethod() != null) {
            ApiSuccessMessage ann = returnType.getMethod().getAnnotation(ApiSuccessMessage.class);
            if (ann != null && !ann.value().isBlank()) {
                message = ann.value();
            }
        }

        return ApiEnvelope.ok(status, message, body);
    }

    private static int resolveHttpStatus(ServerHttpResponse response) {
        if (response instanceof ServletServerHttpResponse servletResponse) {
            HttpServletResponse nativeResponse = servletResponse.getServletResponse();
            int sc = nativeResponse.getStatus();
            if (sc > 0) {
                return sc;
            }
        }
        return 200;
    }
}
