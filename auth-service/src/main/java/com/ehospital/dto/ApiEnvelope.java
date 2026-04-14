package com.ehospital.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Global API response wrapper: {@code success}, HTTP {@code status}, human {@code message}, optional {@code data}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Standard API response envelope")
public class ApiEnvelope<T> {

    @Schema(example = "true")
    private boolean success;

    @Schema(description = "HTTP status code", example = "200")
    private int status;

    @Schema(description = "Human-readable summary")
    private String message;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Response payload; null when no body (e.g. 204)")
    private T data;

    public static <T> ApiEnvelope<T> ok(int status, String message, T data) {
        return ApiEnvelope.<T>builder()
                .success(true)
                .status(status)
                .message(message)
                .data(data)
                .build();
    }

    public static <T> ApiEnvelope<T> fail(int status, String message, T data) {
        return ApiEnvelope.<T>builder()
                .success(false)
                .status(status)
                .message(message)
                .data(data)
                .build();
    }
}
