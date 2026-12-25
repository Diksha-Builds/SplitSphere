package com.splitsphere.dto;

import java.util.Collections;
import java.util.List;

/**
 * Standard JSON response envelope matching docs/api-contract.md:
 * { "success": boolean, "message": string, "data": any, "errors": [] }
 */
public class ApiResponse<T> {

    private final boolean success;
    private final String message;
    private final T data;
    private final List<FieldError> errors;

    public ApiResponse(boolean success, String message, T data, List<FieldError> errors) {
        this.success = success;
        this.message = message;
        this.data = data;
        this.errors = errors == null ? Collections.emptyList() : errors;
    }

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(true, message, data, Collections.emptyList());
    }

    public static <T> ApiResponse<T> error(String message, List<FieldError> errors) {
        return new ApiResponse<>(false, message, null, errors);
    }

    public static <T> ApiResponse<T> error(String message, String field, String code, String detail) {
        return new ApiResponse<>(false, message, null, List.of(new FieldError(field, code, detail)));
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public List<FieldError> getErrors() {
        return errors;
    }
}
