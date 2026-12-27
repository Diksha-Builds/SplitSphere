package com.splitsphere.exception;

import com.splitsphere.dto.FieldError;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

public class ValidationException extends ApiException {

    public ValidationException(String field, String code, String detail) {
        super(HttpServletResponse.SC_BAD_REQUEST, "Validation failed", field, code, detail);
    }

    public ValidationException(List<FieldError> errors) {
        super(HttpServletResponse.SC_BAD_REQUEST, "Validation failed", errors);
    }
}
