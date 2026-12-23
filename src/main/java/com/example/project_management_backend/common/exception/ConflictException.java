package com.example.project_management_backend.common.exception;

import org.springframework.http.HttpStatus;

/** The request does not fit the current state, such as a duplicate or an archived project. */
public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
