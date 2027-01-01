package com.splitsphere.util;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.exception.ApiException;
import com.splitsphere.exception.UnauthorizedException;
import com.splitsphere.exception.ValidationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Shared helpers for Jakarta Servlets and Filters:
 * session attributes, path-ID parsing, and sanitized error responses.
 */
public final class ServletUtil {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServletUtil.class);

    public static final String SESSION_USER_ID = "SPLITSPHERE_USER_ID";
    public static final String ATTR_ACTIVE_MEMBER = "SPLITSPHERE_ACTIVE_MEMBER";
    public static final String ATTR_IS_HISTORICAL_VIEW = "SPLITSPHERE_HISTORICAL_VIEW";
    public static final String ATTR_HISTORICAL_PERIODS = "SPLITSPHERE_HISTORICAL_PERIODS";

    private ServletUtil() {
    }

    public static Integer getSessionUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object attr = session.getAttribute(SESSION_USER_ID);
        return (attr instanceof Integer) ? (Integer) attr : null;
    }

    public static int requireAuthenticatedUserId(HttpServletRequest req) {
        Integer userId = getSessionUserId(req);
        if (userId == null) {
            throw new UnauthorizedException("UNAUTHENTICATED", "Authentication required. Please log in.");
        }
        return userId;
    }

    public static int parsePositiveInt(String raw, String fieldName) {
        try {
            int value = Integer.parseInt(raw);
            if (value <= 0) {
                throw new ValidationException(fieldName, "INVALID_ID", fieldName + " must be a positive integer.");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new ValidationException(fieldName, "INVALID_ID", fieldName + " must be a valid integer.");
        }
    }

    /**
     * Converts exceptions into standard JSON ApiResponse payloads.
     * Never leaks stack traces, SQL queries, passwords, or session IDs.
     */
    public static void handleException(HttpServletResponse resp, Exception ex) throws IOException {
        if (ex instanceof ApiException apiEx) {
            JsonUtil.writeJson(resp, apiEx.getStatusCode(),
                    ApiResponse.error(apiEx.getMessage(), apiEx.getErrors()));
            return;
        }
        LOGGER.error("Unhandled server error ({}): {}", ex.getClass().getSimpleName(), ex.getMessage());
        JsonUtil.writeJson(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                ApiResponse.error("An unexpected internal error occurred.",
                        "server", "INTERNAL_ERROR", "Please try again later."));
    }
}
