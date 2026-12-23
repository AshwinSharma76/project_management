package com.example.project_management_backend.common.exception;

import org.springframework.http.HttpStatus;

/** The record does not exist, or the user may not know that it exists. */
public class NotFoundException extends ApiException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, message);
    }
}
