package com.splitsphere.exception;

import jakarta.servlet.http.HttpServletResponse;

public class ForbiddenException extends ApiException {

    public ForbiddenException(String code, String message) {
        super(HttpServletResponse.SC_FORBIDDEN, message, "authorization", code, message);
    }
}
