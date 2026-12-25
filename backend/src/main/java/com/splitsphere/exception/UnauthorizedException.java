package com.splitsphere.exception;

import jakarta.servlet.http.HttpServletResponse;

public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String code, String message) {
        super(HttpServletResponse.SC_UNAUTHORIZED, message, "auth", code, message);
    }
}
