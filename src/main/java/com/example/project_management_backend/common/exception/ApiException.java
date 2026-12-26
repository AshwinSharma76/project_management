package com.example.project_management_backend.common.exception;

import java.time.Duration;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Base of every exception the application throws on purpose. The message is shown to the user, so it must not
 * contain internal details. {@link ApiExceptionHandler} turns it into a response with this status.
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    /** When it is worth trying again, sent as Retry-After. Null when that is not known. */
    private final Duration retryAfter;

    protected ApiException(HttpStatus status, String message) {
        this(status, message, null);
    }

    protected ApiException(HttpStatus status, String message, Duration retryAfter) {
        super(message);
        this.status = status;
        this.retryAfter = retryAfter;
    }
}
