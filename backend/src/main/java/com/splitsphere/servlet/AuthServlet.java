package com.splitsphere.servlet;

import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.AuthDtos.AuthUserResponse;
import com.splitsphere.dto.AuthDtos.DeleteAccountRequest;
import com.splitsphere.dto.AuthDtos.DeleteAccountResponse;
import com.splitsphere.dto.AuthDtos.LoginRequest;
import com.splitsphere.dto.AuthDtos.PreferencesDto;
import com.splitsphere.dto.AuthDtos.RegisterRequest;
import com.splitsphere.dto.AuthDtos.ResendOtpRequest;
import com.splitsphere.dto.AuthDtos.UpdateProfileRequest;
import com.splitsphere.dto.AuthDtos.VerifyEmailRequest;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.service.auth.AuthService;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;
import com.splitsphere.util.SessionRegistry;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * Handles Authentication & Account endpoints under /api/v1/auth/*.
 *   POST /api/v1/auth/register
 *   POST /api/v1/auth/login
 *   POST /api/v1/auth/logout
 *   GET  /api/v1/auth/me
 *   PUT  /api/v1/auth/me
 *   GET  /api/v1/auth/preferences
 *   PUT  /api/v1/auth/preferences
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
                case "/verify-email" -> handleVerifyEmail(req, resp);
                case "/resend-otp" -> handleResendOtp(req, resp);
                case "/delete-account" -> handleDeleteAccount(req, resp);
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
            int userId = ServletUtil.requireAuthenticatedUserId(req);
            switch (path) {
                case "/me" -> {
                    AuthUserResponse user = authService.getCurrentUser(userId);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Current user retrieved.", user));
                }
                case "/preferences" -> {
                    PreferencesDto prefs = authService.getPreferences(userId);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Notification preferences retrieved.", prefs));
                }
                default -> throw new NotFoundException("endpoint", "NOT_FOUND", "Auth endpoint not found.");
            }
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = normalizePath(req.getPathInfo());
        try {
            int userId = ServletUtil.requireAuthenticatedUserId(req);
            switch (path) {
                case "/me" -> {
                    UpdateProfileRequest body = JsonUtil.readBody(req, UpdateProfileRequest.class);
                    AuthUserResponse updated = authService.updateProfile(userId, body);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Profile updated successfully.", updated));
                }
                case "/preferences" -> {
                    PreferencesDto body = JsonUtil.readBody(req, PreferencesDto.class);
                    PreferencesDto updated = authService.updatePreferences(userId, body);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Notification preferences saved.", updated));
                }
                default -> throw new NotFoundException("endpoint", "NOT_FOUND", "Auth endpoint not found.");
            }
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        RegisterRequest body = JsonUtil.readBody(req, RegisterRequest.class);
        AuthUserResponse created = authService.register(body);
        String msg;
        if (Boolean.TRUE.equals(created.verificationRequired)) {
            msg = Boolean.TRUE.equals(created.emailSent)
                    ? "Account registered. Enter the 6-digit verification code sent to your email."
                    : "Account registered, but the verification email could not be sent. Please try Resend OTP.";
        } else {
            msg = "Account registered successfully.";
        }
        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                ApiResponse.ok(msg, created));
    }

    private void handleVerifyEmail(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        VerifyEmailRequest body = JsonUtil.readBody(req, VerifyEmailRequest.class);
        AuthUserResponse verified = authService.verifyEmail(body);
        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Email verified successfully. You can now log in.", verified));
    }

    private void handleResendOtp(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        ResendOtpRequest body = JsonUtil.readBody(req, ResendOtpRequest.class);
        boolean sent = authService.resendOtp(body);
        String msg = sent
                ? "A new 6-digit verification code has been sent to your email."
                : "Email is already verified. You can log in.";
        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok(msg, java.util.Map.of("emailSent", sent)));
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        LoginRequest body = JsonUtil.readBody(req, LoginRequest.class);
        AuthUserResponse user = authService.login(body);

        // Rotate session ID on login to prevent session fixation attacks
        HttpSession session = req.getSession(false);
        if (session != null) {
            req.changeSessionId();
            session.setAttribute(ServletUtil.SESSION_USER_ID, user.userId);
        } else {
            session = req.getSession(true);
            session.setAttribute(ServletUtil.SESSION_USER_ID, user.userId);
        }
        SessionRegistry.register(user.userId, session);

        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Login successful.", user));
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            SessionRegistry.unregister(session);
            session.invalidate();
        }
        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Logged out successfully.", null));
    }

    private void handleDeleteAccount(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int userId = ServletUtil.requireAuthenticatedUserId(req);
        DeleteAccountRequest body = JsonUtil.readBody(req, DeleteAccountRequest.class);
        DeleteAccountResponse deleted = authService.deleteAccount(userId, body);

        // Invalidate ALL active sessions for this user across every device/tab
        SessionRegistry.invalidateAllForUser(userId);
        HttpSession current = req.getSession(false);
        if (current != null) {
            try {
                current.invalidate();
            } catch (IllegalStateException ignored) {
                // Already invalidated above
            }
        }

        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                ApiResponse.ok("Your account has been deleted.", deleted));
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
