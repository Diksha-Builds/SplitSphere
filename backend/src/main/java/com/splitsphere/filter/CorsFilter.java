package com.splitsphere.filter;

import com.splitsphere.config.AppConfig;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

/**
 * Optional, allowlist-based CORS filter for local development (e.g., VS Code Live Server
 * on port 5500 talking to Tomcat on port 8080).
 *
 * Strictly disabled when cors.allowed.origins is empty (default for same-origin WAR deployment).
 * Never emits wildcard "*" when credentials are enabled.
 */
public class CorsFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String origin = req.getHeader("Origin");
        if (origin != null && !origin.isBlank()) {
            List<String> allowed = AppConfig.getCorsAllowedOrigins();
            if (allowed.contains(origin)) {
                resp.setHeader("Access-Control-Allow-Origin", origin);
                resp.setHeader("Vary", "Origin");
                resp.setHeader("Access-Control-Allow-Credentials", "true");
                resp.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
                resp.setHeader("Access-Control-Allow-Headers", "Content-Type, Accept, X-Requested-With");
                resp.setHeader("Access-Control-Max-Age", "600");

                if ("OPTIONS".equalsIgnoreCase(req.getMethod())) {
                    resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
                    return;
                }
            }
        }

        chain.doFilter(request, response);
    }
}
