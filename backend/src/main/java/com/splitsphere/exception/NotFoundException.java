package com.splitsphere.exception;

import jakarta.servlet.http.HttpServletResponse;

public class NotFoundException extends ApiException {

    public NotFoundException(String field, String code, String message) {
        super(HttpServletResponse.SC_NOT_FOUND, message, field, code, message);
    }
}
