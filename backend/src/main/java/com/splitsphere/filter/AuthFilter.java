package com.splitsphere.filter;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Ensures all /api/v1/* endpoints require an authenticated HttpSession,
 * except public POST /api/v1/auth/register and POST /api/v1/auth/login.
 * Registered explicitly in web.xml to guarantee execution before HouseholdAccessFilter.
 */
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String contextPath = req.getContextPath();
        String uri = req.getRequestURI();
        String path = uri.substring(contextPath.length());
        String method = req.getMethod();

        if (isPublicEndpoint(method, path)) {
            chain.doFilter(request, response);
            return;
        }

        if (ServletUtil.getSessionUserId(req) == null) {
            JsonUtil.writeJson(resp, HttpServletResponse.SC_UNAUTHORIZED,
                    ApiResponse.error("Authentication required. Please log in.",
                            "auth", "UNAUTHENTICATED", "No active session found."));
            return;
        }

        chain.doFilter(request, response);
    }

    private boolean isPublicEndpoint(String method, String path) {
        if (!"POST".equalsIgnoreCase(method)) {
            return false;
        }
        return "/api/v1/auth/register".equals(path)
                || "/api/v1/auth/login".equals(path)
                || "/api/v1/auth/verify-email".equals(path)
                || "/api/v1/auth/resend-otp".equals(path);
    }
}
