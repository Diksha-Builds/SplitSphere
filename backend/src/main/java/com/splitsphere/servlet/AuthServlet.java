package com.splitsphere.servlet;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.AuthDtos.AuthUserResponse;
import com.splitsphere.dto.AuthDtos.LoginRequest;
import com.splitsphere.dto.AuthDtos.RegisterRequest;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.service.auth.AuthService;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * Handles Authentication endpoints under /api/v1/auth/*.
 *   POST /api/v1/auth/register
 *   POST /api/v1/auth/login
 *   POST /api/v1/auth/logout
 *   GET  /api/v1/auth/me
 */
@WebServlet(name = "AuthServlet", urlPatterns = {"/api/v1/auth/*"})
public class AuthServlet extends HttpServlet {

    private final AuthService authService = new AuthService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = normalizePath(req.getPathInfo());
        try {
            switch (path) {
                case "/register" -> handleRegister(req, resp);
                case "/login" -> handleLogin(req, resp);
                case "/logout" -> handleLogout(req, resp);
                default -> throw new NotFoundException("endpoint", "NOT_FOUND", "Auth endpoint not found.");
            }
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = normalizePath(req.getPathInfo());
        try {
            if ("/me".equals(path)) {
                int userId = ServletUtil.requireAuthenticatedUserId(req);
                AuthUserResponse user = authService.getCurrentUser(userId);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Current user retrieved.", user));
                return;
            }
            throw new NotFoundException("endpoint", "NOT_FOUND", "Auth endpoint not found.");
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        RegisterRequest body = JsonUtil.readBody(req, RegisterRequest.class);
        AuthUserResponse created = authService.register(body);
        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                ApiResponse.ok("Account registered successfully.", created));
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginRequest body = JsonUtil.readBody(req, LoginRequest.class);
        AuthUserResponse user = authService.login(body);

        // Rotate session ID on login to prevent session fixation attacks
        HttpSession existing = req.getSession(false);
        if (existing != null) {
            req.changeSessionId();
            existing.setAttribute(ServletUtil.SESSION_USER_ID, user.userId);
        } else {
            HttpSession newSession = req.getSession(true);
            newSession.setAttribute(ServletUtil.SESSION_USER_ID, user.userId);
        }

        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Login successful.", user));
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Logged out successfully.", null));
    }

    private String normalizePath(String pathInfo) {
        if (pathInfo == null || pathInfo.isEmpty()) {
            return "/";
        }
        return pathInfo.length() > 1 && pathInfo.endsWith("/")
                ? pathInfo.substring(0, pathInfo.length() - 1)
                : pathInfo;
    }
}
