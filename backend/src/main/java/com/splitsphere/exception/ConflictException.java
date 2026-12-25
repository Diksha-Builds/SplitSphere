package com.splitsphere.exception;

import jakarta.servlet.http.HttpServletResponse;

public class ConflictException extends ApiException {

    public ConflictException(String field, String code, String message) {
        super(HttpServletResponse.SC_CONFLICT, message, field, code, message);
    }
}
