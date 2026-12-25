package com.splitsphere.service.auth;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.UserDao;
import com.splitsphere.dto.AuthDtos.ActiveHouseholdSummary;
import com.splitsphere.dto.AuthDtos.AuthUserResponse;
import com.splitsphere.dto.AuthDtos.LoginRequest;
import com.splitsphere.dto.AuthDtos.RegisterRequest;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.UnauthorizedException;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.User;
import com.splitsphere.util.PasswordUtil;
import com.splitsphere.validation.InputValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Optional;

public class AuthService {

    private final UserDao userDao = new UserDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();

    public AuthUserResponse register(RegisterRequest req) throws SQLException {
        InputValidator.validateRegister(req.fullName, req.email, req.phone, req.password);

        String normalizedEmail = InputValidator.normalizeEmail(req.email);
        String trimmedName = req.fullName.trim();
        String trimmedPhone = InputValidator.trimOrNull(req.phone);
        String passwordHash = PasswordUtil.hash(req.password);

        try (Connection conn = DBConnection.getConnection()) {
            if (userDao.existsByEmail(conn, normalizedEmail)) {
                throw new ConflictException("email", "DUPLICATE_EMAIL",
                        "An account with this email address already exists.");
            }

            User user = new User();
            user.setFullName(trimmedName);
            user.setEmail(normalizedEmail);
            user.setPhone(trimmedPhone);
            user.setPasswordHash(passwordHash);

            int userId;
            try {
                userId = userDao.insert(conn, user);
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException("email", "DUPLICATE_EMAIL",
                        "An account with this email address already exists.");
            }

            return new AuthUserResponse(userId, trimmedName, normalizedEmail, null);
        }
    }

    public AuthUserResponse login(LoginRequest req) throws SQLException {
        InputValidator.validateLogin(req.email, req.password);
        String normalizedEmail = InputValidator.normalizeEmail(req.email);

        try (Connection conn = DBConnection.getConnection()) {
            User user = userDao.findByEmail(conn, normalizedEmail)
                    .orElseThrow(() -> new UnauthorizedException(
                            "INVALID_CREDENTIALS", "Invalid email or password."));

            if (!PasswordUtil.verify(req.password, user.getPasswordHash())) {
                throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password.");
            }

            if (!user.isActive()) {
                throw new ForbiddenException("ACCOUNT_INACTIVE", "This account is inactive.");
            }

            ActiveHouseholdSummary household = loadActiveHouseholdSummary(conn, user.getUserId());
            return new AuthUserResponse(user.getUserId(), user.getFullName(), user.getEmail(), household);
        }
    }

    public AuthUserResponse getCurrentUser(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            User user = userDao.findById(conn, userId)
                    .orElseThrow(() -> new UnauthorizedException(
                            "UNAUTHENTICATED", "Session user no longer exists."));

            if (!user.isActive()) {
                throw new ForbiddenException("ACCOUNT_INACTIVE", "This account is inactive.");
            }

            ActiveHouseholdSummary household = loadActiveHouseholdSummary(conn, user.getUserId());
            return new AuthUserResponse(user.getUserId(), user.getFullName(), user.getEmail(), household);
        }
    }

    private ActiveHouseholdSummary loadActiveHouseholdSummary(Connection conn, int userId) throws SQLException {
        Optional<HouseholdMember> active = memberDao.findActiveByUserId(conn, userId);
        if (active.isEmpty()) {
            return null;
        }
        HouseholdMember m = active.get();
        return new ActiveHouseholdSummary(m.getHouseholdId(), m.getHouseholdName(), m.getRole());
    }
}
