package com.splitsphere.service.auth;

import com.splitsphere.config.AppConfig;
import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.EmailVerificationOtpDao;
import com.splitsphere.dao.HouseholdDao;
import com.splitsphere.dao.HouseholdInvitationDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.UserDao;
import com.splitsphere.dao.UserPreferencesDao;
import com.splitsphere.dto.AuthDtos.ActiveHouseholdSummary;
import com.splitsphere.dto.AuthDtos.AuthUserResponse;
import com.splitsphere.dto.AuthDtos.DeleteAccountRequest;
import com.splitsphere.dto.AuthDtos.DeleteAccountResponse;
import com.splitsphere.dto.AuthDtos.LoginRequest;
import com.splitsphere.dto.AuthDtos.PastHouseholdSummary;
import com.splitsphere.dto.AuthDtos.PreferencesDto;
import com.splitsphere.dto.AuthDtos.RegisterRequest;
import com.splitsphere.dto.AuthDtos.ResendOtpRequest;
import com.splitsphere.dto.AuthDtos.UpdateProfileRequest;
import com.splitsphere.dto.AuthDtos.VerifyEmailRequest;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.UnauthorizedException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.Household;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.User;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.OtpUtil;
import com.splitsphere.util.PasswordUtil;
import com.splitsphere.validation.InputValidator;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public class AuthService {

    private static final Pattern OTP_PATTERN = Pattern.compile("^\\d{6}$");
    private static final String DELETED_NAME_SUFFIX = " (deleted account)";

    private final UserDao userDao = new UserDao();
    private final EmailVerificationOtpDao otpDao = new EmailVerificationOtpDao();
    private final EmailService emailService = new EmailService();
    private final HouseholdDao householdDao = new HouseholdDao();
    private final HouseholdInvitationDao invitationDao = new HouseholdInvitationDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final UserPreferencesDao preferencesDao = new UserPreferencesDao();

    public AuthUserResponse register(RegisterRequest req) throws SQLException {
        if (req == null) {
            InputValidator.validateRegister(null, null, null, null);
        }
        InputValidator.validateRegister(req.fullName, req.email, req.phone, req.password);

        String normalizedEmail = InputValidator.normalizeEmail(req.email);
        String trimmedName = req.fullName.trim();
        String trimmedPhone = InputValidator.trimOrNull(req.phone);
        String passwordHash = PasswordUtil.hash(req.password);

        boolean smtpEnabled = AppConfig.isSmtpConfigured();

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
            user.setEmailVerified(!smtpEnabled);

            int userId;
            try {
                userId = userDao.insert(conn, user);
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException("email", "DUPLICATE_EMAIL",
                        "An account with this email address already exists.");
            }

            boolean emailSent = false;
            if (smtpEnabled) {
                emailSent = issueAndSendOtpQuietly(conn, userId, normalizedEmail, trimmedName);
            }

            return new AuthUserResponse(
                    userId,
                    trimmedName,
                    normalizedEmail,
                    trimmedPhone,
                    null,
                    !smtpEnabled,
                    smtpEnabled,
                    emailSent,
                    null,
                    List.of()
            );
        }
    }

    public AuthUserResponse login(LoginRequest req) throws SQLException {
        if (req == null) {
            InputValidator.validateLogin(null, null);
        }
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

            if (AppConfig.isSmtpConfigured() && !user.isEmailVerified()) {
                throw new ForbiddenException("EMAIL_NOT_VERIFIED",
                        "Please verify your email address with the 6-digit OTP before logging in.");
            }

            return buildAuthUserResponse(conn, user);
        }
    }

    public AuthUserResponse verifyEmail(VerifyEmailRequest req) throws SQLException {
        if (!AppConfig.isSmtpConfigured()) {
            throw new ValidationException("otp", "EMAIL_VERIFICATION_DISABLED",
                    "Email verification is not enabled on this server.");
        }
        String normalizedEmail = InputValidator.validateAndNormalizeEmail(req == null ? null : req.email);
        String otp = (req == null || req.otp == null) ? "" : req.otp.trim();
        if (!OTP_PATTERN.matcher(otp).matches()) {
            throw new ValidationException("otp", "INVALID_OTP_FORMAT",
                    "Please enter the 6-digit numeric verification code.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            User user = userDao.findByEmail(conn, normalizedEmail)
                    .orElseThrow(() -> new ValidationException("email", "USER_NOT_FOUND",
                            "No account found with that email address."));

            if (user.isEmailVerified()) {
                conn.commit();
                return buildAuthUserResponse(conn, user);
            }

            EmailVerificationOtpDao.OtpRecord latest = otpDao.findLatestActiveForUpdate(conn, user.getUserId())
                    .orElseThrow(() -> new ValidationException("otp", "OTP_NOT_FOUND",
                            "No active verification code found. Please request a new OTP."));

            if (latest.expiresAt() == null || latest.expiresAt().toInstant().isBefore(Instant.now())) {
                otpDao.markConsumed(conn, latest.otpId());
                conn.commit();
                throw new ValidationException("otp", "OTP_EXPIRED",
                        "This verification code has expired. Please request a new OTP.");
            }

            if (latest.attemptsUsed() >= latest.maxAttempts()) {
                conn.commit();
                throw new ConflictException("otp", "OTP_MAX_ATTEMPTS",
                        "Maximum verification attempts reached. Please request a new OTP.");
            }

            String providedHash = OtpUtil.sha256Hex(otp);
            if (!OtpUtil.constantTimeEquals(providedHash, latest.otpHash())) {
                otpDao.incrementAttempts(conn, latest.otpId());
                int remaining = Math.max(0, latest.maxAttempts() - (latest.attemptsUsed() + 1));
                conn.commit();
                if (remaining == 0) {
                    throw new ConflictException("otp", "OTP_MAX_ATTEMPTS",
                            "Incorrect code. Maximum verification attempts reached — please request a new OTP.");
                }
                throw new ValidationException("otp", "INVALID_OTP",
                        "Incorrect verification code. " + remaining + " attempt(s) remaining.");
            }

            otpDao.markConsumed(conn, latest.otpId());
            userDao.markEmailVerified(conn, user.getUserId());
            user.setEmailVerified(true);

            conn.commit();
            return buildAuthUserResponse(conn, user);
        } catch (Exception e) {
            if (e instanceof ValidationException || e instanceof ConflictException) {
                throw e;
            }
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public boolean resendOtp(ResendOtpRequest req) throws SQLException {
        if (!AppConfig.isSmtpConfigured()) {
            throw new ValidationException("otp", "EMAIL_VERIFICATION_DISABLED",
                    "Email verification is not enabled on this server.");
        }
        String normalizedEmail = InputValidator.validateAndNormalizeEmail(req == null ? null : req.email);

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            User user = userDao.findByEmail(conn, normalizedEmail)
                    .orElseThrow(() -> new ValidationException("email", "USER_NOT_FOUND",
                            "No account found with that email address."));

            if (user.isEmailVerified()) {
                conn.commit();
                return false;
            }

            int cooldownSec = AppConfig.getOtpResendCooldownSeconds();
            if (cooldownSec > 0) {
                Optional<Timestamp> lastCreated = otpDao.findLatestCreatedAt(conn, user.getUserId());
                if (lastCreated.isPresent()) {
                    long elapsedSec = java.time.Duration.between(lastCreated.get().toInstant(), Instant.now()).getSeconds();
                    if (elapsedSec < cooldownSec) {
                        long waitSec = cooldownSec - elapsedSec;
                        throw new ConflictException("otp", "OTP_COOLDOWN",
                                "Please wait " + waitSec + " second(s) before requesting another verification code.");
                    }
                }
            }

            int expiryMinutes = AppConfig.getOtpExpiryMinutes();
            int maxAttempts = AppConfig.getOtpMaxAttempts();
            String otp = OtpUtil.generateSixDigitOtp();
            String otpHash = OtpUtil.sha256Hex(otp);
            Timestamp expiresAt = Timestamp.from(Instant.now().plus(expiryMinutes, ChronoUnit.MINUTES));

            otpDao.invalidateActiveOtps(conn, user.getUserId());
            otpDao.insert(conn, user.getUserId(), otpHash, expiresAt, maxAttempts);

            // Send inside txn so failed SMTP rolls back cooldown/invalidated OTP cleanly
            emailService.sendVerificationOtp(user.getEmail(), user.getFullName(), otp, expiryMinutes);

            conn.commit();
            return true;
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    private boolean issueAndSendOtpQuietly(Connection conn, int userId, String email, String fullName)
            throws SQLException {
        int expiryMinutes = AppConfig.getOtpExpiryMinutes();
        int maxAttempts = AppConfig.getOtpMaxAttempts();
        String otp = OtpUtil.generateSixDigitOtp();
        String otpHash = OtpUtil.sha256Hex(otp);
        Timestamp expiresAt = Timestamp.from(Instant.now().plus(expiryMinutes, ChronoUnit.MINUTES));

        otpDao.invalidateActiveOtps(conn, userId);
        otpDao.insert(conn, userId, otpHash, expiresAt, maxAttempts);
        try {
            emailService.sendVerificationOtp(email, fullName, otp, expiryMinutes);
            return true;
        } catch (RuntimeException ignored) {
            // Do not leak SMTP details or OTP; caller tells user email failed and offers resend
            return false;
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

            return buildAuthUserResponse(conn, user);
        }
    }

    public AuthUserResponse updateProfile(int userId, UpdateProfileRequest req) throws SQLException {
        if (req == null) {
            InputValidator.validateProfileUpdate(null, null, null, null);
        }
        InputValidator.validateProfileUpdate(req.fullName, req.email, req.phone, req.upiId);

        String trimmedName = req.fullName.trim();
        String normalizedEmail = InputValidator.normalizeEmail(req.email);
        String trimmedPhone = InputValidator.trimOrNull(req.phone);
        String trimmedUpiId = InputValidator.trimOrNull(req.upiId);

        try (Connection conn = DBConnection.getConnection()) {
            userDao.findById(conn, userId)
                    .orElseThrow(() -> new UnauthorizedException(
                            "UNAUTHENTICATED", "Session user no longer exists."));

            if (userDao.existsByEmailExcludingUser(conn, normalizedEmail, userId)) {
                throw new ConflictException("email", "DUPLICATE_EMAIL",
                        "That email address is already used by another account.");
            }

            try {
                userDao.updateProfile(conn, userId, trimmedName, normalizedEmail, trimmedPhone, trimmedUpiId);
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException("email", "DUPLICATE_EMAIL",
                        "That email address is already used by another account.");
            }

            User updated = userDao.findById(conn, userId)
                    .orElseThrow(() -> new IllegalStateException("Updated user could not be reloaded."));
            return buildAuthUserResponse(conn, updated);
        }
    }

    public DeleteAccountResponse deleteAccount(int userId, DeleteAccountRequest req) throws SQLException {
        if (req == null || req.password == null || req.password.isEmpty()) {
            throw new ValidationException("password", "REQUIRED",
                    "Current password is required to delete your account.");
        }
        if (!Boolean.TRUE.equals(req.confirmed)) {
            throw new ValidationException("confirmed", "CONFIRMATION_REQUIRED",
                    "Please confirm that you want to permanently deactivate your account.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            User user = userDao.findByIdForUpdate(conn, userId)
                    .orElseThrow(() -> new UnauthorizedException(
                            "UNAUTHENTICATED", "Session user no longer exists."));

            if (!user.isActive()) {
                throw new ForbiddenException("ACCOUNT_INACTIVE", "This account has already been deleted.");
            }

            if (!PasswordUtil.verify(req.password, user.getPasswordHash())) {
                throw new ValidationException("password", "INVALID_PASSWORD",
                        "Current password is incorrect.");
            }

            // Block deletion if user owes money, is owed money, or has payments awaiting proof or approval in ANY household
            List<Integer> householdIds = memberDao.findAllHouseholdIdsByUser(conn, userId);
            List<HouseholdMemberDao.DeletionHouseholdSummary> blockers = new ArrayList<>();
            for (Integer hid : householdIds) {
                HouseholdMemberDao.DeletionHouseholdSummary summary =
                        memberDao.getDeletionHouseholdSummary(conn, hid, userId);
                if (summary.hasBlockers()) {
                    blockers.add(summary);
                }
            }
            if (!blockers.isEmpty()) {
                throw new ConflictException("account", "UNSETTLED_OBLIGATIONS",
                        buildDeletionBlockerMessage(blockers));
            }

            boolean householdArchived = false;
            Optional<HouseholdMember> activeOpt = memberDao.findActiveByUserId(conn, userId);
            if (activeOpt.isPresent()) {
                HouseholdMember active = activeOpt.get();
                int hid = active.getHouseholdId();

                householdDao.findByIdForUpdate(conn, hid)
                        .filter(Household::isActive)
                        .ifPresent(h -> {
                            // locked in current transaction
                        });
                int activeCount = householdDao.countActiveMembers(conn, hid);

                if (active.isAdmin() && activeCount > 1) {
                    throw new ConflictException("account", "ADMIN_TRANSFER_REQUIRED",
                            "You are the Admin of \"" + active.getHouseholdName()
                                    + "\". Transfer the Admin role to another active member before deleting your account.");
                }

                memberDao.markInactive(conn, active.getMemberId(), HouseholdMember.STATUS_LEFT);

                activityLogDao.insert(conn, new ActivityLog(
                        hid,
                        userId,
                        "MEMBER",
                        active.getMemberId(),
                        "ACCOUNT_DELETED",
                        formatDeletedDisplayName(user.getFullName()) + " deleted their account and left the household.",
                        JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_ACTIVE)),
                        JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_LEFT))
                ));

                if (activeCount == 1) {
                    householdDao.archive(conn, hid);
                    int revokedCount = invitationDao.revokeAllActiveByHousehold(conn, hid);
                    householdArchived = true;
                    Map<String, Object> details = new LinkedHashMap<>();
                    details.put("isActive", false);
                    details.put("revokedInvitations", revokedCount);
                    activityLogDao.insert(conn, new ActivityLog(
                            hid,
                            userId,
                            "HOUSEHOLD",
                            hid,
                            "ARCHIVE_HOUSEHOLD",
                            "Archived household after sole remaining member deleted their account and revoked "
                                    + revokedCount + " active invitation(s).",
                            JsonUtil.toJson(Map.of("isActive", true)),
                            JsonUtil.toJson(details)
                    ));
                }
            }

            String deletedName = formatDeletedDisplayName(user.getFullName());
            String placeholderEmail = generateDeletedEmailPlaceholder(userId);
            String unusablePassword = generateUnusablePasswordHash();

            otpDao.invalidateActiveOtps(conn, userId);

            if (!userDao.softDeleteAccount(conn, userId, deletedName, placeholderEmail, unusablePassword)) {
                throw new IllegalStateException("Account could not be deactivated.");
            }

            conn.commit();
            return new DeleteAccountResponse(true, householdArchived);
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public static String formatDeletedDisplayName(String originalName) {
        String base = (originalName == null || originalName.isBlank()) ? "User" : originalName.trim();
        if (base.endsWith(DELETED_NAME_SUFFIX)) {
            return base.length() <= 100 ? base : base.substring(0, 100);
        }
        int maxBase = 100 - DELETED_NAME_SUFFIX.length();
        if (base.length() > maxBase) {
            base = base.substring(0, maxBase).trim();
        }
        return base + DELETED_NAME_SUFFIX;
    }

    public static String generateDeletedEmailPlaceholder(int userId) {
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return "deleted-" + userId + "-" + System.currentTimeMillis() + "-" + rand + "@deleted.invalid";
    }

    public static String generateUnusablePasswordHash() {
        return "!DELETED!" + UUID.randomUUID();
    }

    public static String buildDeletionBlockerMessage(List<HouseholdMemberDao.DeletionHouseholdSummary> blockers) {
        List<String> perHousehold = new ArrayList<>();
        for (HouseholdMemberDao.DeletionHouseholdSummary b : blockers) {
            List<String> parts = new ArrayList<>();
            if (b.userOwes().compareTo(BigDecimal.ZERO) > 0) {
                parts.add("you owe ₹" + b.userOwes().toPlainString());
            }
            if (b.owedToUser().compareTo(BigDecimal.ZERO) > 0) {
                parts.add("you are owed ₹" + b.owedToUser().toPlainString());
            }
            if (b.awaitingProofCount() > 0) {
                parts.add(b.awaitingProofCount() + " payment(s) awaiting proof");
            }
            if (b.awaitingApprovalCount() > 0) {
                parts.add(b.awaitingApprovalCount() + " payment(s) awaiting approval");
            }
            if (b.awaitingProofCount() == 0 && b.awaitingApprovalCount() == 0 && b.pendingAllocationCount() > 0) {
                parts.add(b.pendingAllocationCount() + " pending payment allocation(s)");
            }
            String detail = parts.isEmpty() ? "unsettled obligations remain" : String.join(", ", parts);
            perHousehold.add(b.householdName() + ": " + detail);
        }
        return "Cannot delete your account until all balances and payments are cleared — "
                + String.join("; ", perHousehold) + ".";
    }

    public PreferencesDto getPreferences(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return preferencesDao.findByUserId(conn, userId);
        }
    }

    public PreferencesDto updatePreferences(int userId, PreferencesDto req) throws SQLException {
        PreferencesDto toSave = req == null
                ? new PreferencesDto(true, true, true)
                : new PreferencesDto(req.expenseUpdates, req.settlementReminders, req.budgetAlerts);
        try (Connection conn = DBConnection.getConnection()) {
            preferencesDao.upsert(conn, userId, toSave);
            return preferencesDao.findByUserId(conn, userId);
        }
    }

    private AuthUserResponse buildAuthUserResponse(Connection conn, User user) throws SQLException {
        ActiveHouseholdSummary active = loadActiveHouseholdSummary(conn, user.getUserId());
        List<PastHouseholdSummary> past = loadPastHouseholds(conn, user.getUserId());
        return new AuthUserResponse(
                user.getUserId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                user.getUpiId(),
                user.isEmailVerified(),
                AppConfig.isSmtpConfigured() ? !user.isEmailVerified() : null,
                null,
                active,
                past
        );
    }

    private ActiveHouseholdSummary loadActiveHouseholdSummary(Connection conn, int userId) throws SQLException {
        Optional<HouseholdMember> active = memberDao.findActiveByUserId(conn, userId);
        if (active.isEmpty()) {
            return null;
        }
        HouseholdMember m = active.get();
        return new ActiveHouseholdSummary(m.getHouseholdId(), m.getHouseholdName(), m.getRole());
    }

    private List<PastHouseholdSummary> loadPastHouseholds(Connection conn, int userId) throws SQLException {
        List<HouseholdMember> rows = memberDao.findPastMembershipsByUser(conn, userId);
        List<PastHouseholdSummary> list = new ArrayList<>(rows.size());
        for (HouseholdMember m : rows) {
            list.add(new PastHouseholdSummary(
                    m.getHouseholdId(),
                    m.getHouseholdName(),
                    m.getRole(),
                    m.getStatus(),
                    m.getJoinedAt(),
                    m.getLeftAt()
            ));
        }
        return list;
    }
}
