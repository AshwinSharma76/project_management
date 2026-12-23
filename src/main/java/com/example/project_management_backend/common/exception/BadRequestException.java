package com.example.project_management_backend.common.exception;

import org.springframework.http.HttpStatus;

/** The input is well-formed but makes no sense, such as an end before the start. */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}
