package com.example.project_management_backend.common.exception;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** Too many attempts: the user has to wait. */
public class TooManyRequestsException extends ApiException {

    public TooManyRequestsException(String message) {
        super(HttpStatus.TOO_MANY_REQUESTS, message);
    }

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, message, retryAfter);
    }
}
