package com.example.project_management_backend.common.dto;

import com.example.project_management_backend.common.filter.RequestLoggingFilter;
import java.time.Instant;
import java.util.Map;
import org.slf4j.MDC;

/**
 * The one response shape for the whole project. Every controller returns it, and every error uses it too.
 * All fields are always present; the ones that do not apply are null.
 *
 * @param errors validation messages by field name
 */
public record ApiResponse<T>(
        boolean success, String message, T data, Map<String, String> errors, String requestId, Instant timestamp) {

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(true, message, data, null, MDC.get(RequestLoggingFilter.REQUEST_ID), Instant.now());
    }

    public static ApiResponse<Void> error(String message) {
        return error(message, null, MDC.get(RequestLoggingFilter.REQUEST_ID));
    }

    /** An error that still has something to report, such as a failed health check. */
    public static <T> ApiResponse<T> error(String message, T data) {
        return new ApiResponse<>(false, message, data, null, MDC.get(RequestLoggingFilter.REQUEST_ID), Instant.now());
    }

    public static ApiResponse<Void> error(String message, Map<String, String> errors, String requestId) {
        return new ApiResponse<>(false, message, null, errors, requestId, Instant.now());
    }
}
