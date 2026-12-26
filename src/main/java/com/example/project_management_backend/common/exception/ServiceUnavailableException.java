package com.example.project_management_backend.common.exception;

import java.time.Duration;
import org.springframework.http.HttpStatus;

/** Something the request needs is not available right now, such as the mail server. */
public class ServiceUnavailableException extends ApiException {

    public ServiceUnavailableException(String message) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    public ServiceUnavailableException(String message, Duration retryAfter) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message, retryAfter);
    }
}
