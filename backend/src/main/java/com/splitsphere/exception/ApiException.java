package com.splitsphere.exception;

import com.splitsphere.dto.FieldError;

import java.util.Collections;
import java.util.List;

/**
 * Base runtime exception mapped cleanly to the standard JSON API error envelope.
 */
public class ApiException extends RuntimeException {

    private final int statusCode;
    private final List<FieldError> errors;

    public ApiException(int statusCode, String message, String field, String code, String detail) {
        super(message);
        this.statusCode = statusCode;
        this.errors = List.of(new FieldError(field, code, detail));
    }

    public ApiException(int statusCode, String message, List<FieldError> errors) {
        super(message);
        this.statusCode = statusCode;
        this.errors = errors == null ? Collections.emptyList() : List.copyOf(errors);
    }

    public int getStatusCode() {
        return statusCode;
    }

    public List<FieldError> getErrors() {
        return errors;
    }
}
