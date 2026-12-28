package com.example.project_management_backend.common.exception;

import java.util.Map;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/** An uploaded sheet has mistakes, so nothing of it was saved. */
@Getter
public class InvalidSheetException extends ApiException {

    /** Messages by cell, such as D5. Not all of them when there are very many. */
    private final Map<String, String> errors;

    public InvalidSheetException(int count, Map<String, String> errors) {
        super(HttpStatus.BAD_REQUEST, "The sheet has " + count + (count == 1 ? " mistake" : " mistakes")
                + ". Nothing was saved.");
        this.errors = errors;
    }
}
