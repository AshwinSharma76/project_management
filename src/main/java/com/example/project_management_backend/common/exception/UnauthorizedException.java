package com.example.project_management_backend.common.exception;

import org.springframework.http.HttpStatus;

/** Wrong login data, or a session that is no longer valid. */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String message) {
        super(HttpStatus.UNAUTHORIZED, message);
    }
}
