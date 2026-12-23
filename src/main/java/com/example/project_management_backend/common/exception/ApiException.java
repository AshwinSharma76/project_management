package com.example.project_management_backend.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Base of every exception the application throws on purpose. The message is shown to the user, so it must not
 * contain internal details. {@link ApiExceptionHandler} turns it into a response with this status.
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
