package com.splitsphere.validation;

import com.splitsphere.dto.FieldError;
import com.splitsphere.exception.ValidationException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Central Phase 1 input validation rules matching the approved specifications.
 */
public final class InputValidator {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^[0-9+\\-\\s]{7,20}$");
    private static final Pattern INVITE_CODE_PATTERN =
            Pattern.compile("^[A-Z0-9]{6,20}$");
    private static final Pattern UPI_ID_PATTERN =
            Pattern.compile("^[A-Za-z0-9._\\-]{2,64}@[A-Za-z]{2,35}$");

    private InputValidator() {
    }

    public static String normalizeEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public static String normalizeInviteCode(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    public static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static void validateRegister(String fullName, String email, String phone, String password) {
        List<FieldError> errors = new ArrayList<>();

        checkFullName(fullName, errors);
        checkEmail(email, errors);
        checkPhone(phone, errors);
        checkPassword(password, errors);

        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public static void validateLogin(String email, String password) {
        List<FieldError> errors = new ArrayList<>();
        checkEmail(email, errors);
        if (password == null || password.isEmpty()) {
            errors.add(new FieldError("password", "REQUIRED", "Password is required."));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public static void validateHouseholdInput(String householdName, String address) {
        List<FieldError> errors = new ArrayList<>();
        String trimmedName = householdName == null ? "" : householdName.trim();
        if (trimmedName.length() < 2 || trimmedName.length() > 100) {
            errors.add(new FieldError("householdName", "INVALID_LENGTH",
                    "Household name must be between 2 and 100 characters."));
        }
        if (address != null && address.trim().length() > 255) {
            errors.add(new FieldError("address", "INVALID_LENGTH",
                    "Address cannot exceed 255 characters."));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public static String validateAndNormalizeInviteCode(String inviteCode) {
        String normalized = normalizeInviteCode(inviteCode);
        if (normalized == null || !INVITE_CODE_PATTERN.matcher(normalized).matches()) {
            throw new ValidationException("inviteCode", "INVALID_INVITE_CODE",
                    "Invitation code must be 6–20 uppercase letters or digits.");
        }
        return normalized;
    }

    public static String validateAndNormalizeEmail(String email) {
        List<FieldError> errors = new ArrayList<>();
        checkEmail(email, errors);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return normalizeEmail(email);
    }

    public static void validateInvitationOptions(Integer maxUses, Integer expiresInDays) {
        List<FieldError> errors = new ArrayList<>();
        if (maxUses != null && maxUses <= 0) {
            errors.add(new FieldError("maxUses", "INVALID_VALUE", "maxUses must be greater than 0."));
        }
        if (expiresInDays != null && (expiresInDays < 1 || expiresInDays > 365)) {
            errors.add(new FieldError("expiresInDays", "INVALID_VALUE",
                    "expiresInDays must be between 1 and 365."));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public static void validatePositiveId(Integer id, String fieldName) {
        if (id == null || id <= 0) {
            throw new ValidationException(fieldName, "INVALID_ID", fieldName + " must be a positive integer.");
        }
    }

    private static void checkFullName(String fullName, List<FieldError> errors) {
        String trimmed = fullName == null ? "" : fullName.trim();
        if (trimmed.length() < 2 || trimmed.length() > 100) {
            errors.add(new FieldError("fullName", "INVALID_LENGTH",
                    "Full name must be between 2 and 100 characters."));
        }
    }

    private static void checkEmail(String email, List<FieldError> errors) {
        String normalized = normalizeEmail(email);
        if (normalized == null || normalized.isEmpty()) {
            errors.add(new FieldError("email", "REQUIRED", "Email address is required."));
        } else if (normalized.length() > 150 || !EMAIL_PATTERN.matcher(normalized).matches()) {
            errors.add(new FieldError("email", "INVALID_EMAIL", "Please enter a valid email address."));
        }
    }

    private static void checkPhone(String phone, List<FieldError> errors) {
        String trimmed = trimOrNull(phone);
        if (trimmed == null) {
            return;
        }
        if (!PHONE_PATTERN.matcher(trimmed).matches()) {
            errors.add(new FieldError("phone", "INVALID_PHONE",
                    "Phone must be 7–20 characters containing only digits, spaces, + or -."));
            return;
        }
        long digitCount = trimmed.chars().filter(Character::isDigit).count();
        if (digitCount < 7) {
            errors.add(new FieldError("phone", "INVALID_PHONE",
                    "Phone number must contain at least 7 digits."));
        }
    }

    public static void validateProfileUpdate(String fullName, String email, String phone) {
        validateProfileUpdate(fullName, email, phone, null);
    }

    public static void validateProfileUpdate(String fullName, String email, String phone, String upiId) {
        List<FieldError> errors = new ArrayList<>();
        checkFullName(fullName, errors);
        checkEmail(email, errors);
        checkPhone(phone, errors);
        checkUpiId(upiId, errors);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
    }

    public static String validateUpiId(String upiId) {
        List<FieldError> errors = new ArrayList<>();
        checkUpiId(upiId, errors);
        if (!errors.isEmpty()) {
            throw new ValidationException(errors);
        }
        return trimOrNull(upiId);
    }

    private static void checkUpiId(String upiId, List<FieldError> errors) {
        String trimmed = trimOrNull(upiId);
        if (trimmed == null) {
            errors.add(new FieldError("upiId", "REQUIRED",
                    "UPI ID is required (for example: name@okaxis)."));
            return;
        }
        if (trimmed.length() > 100 || !UPI_ID_PATTERN.matcher(trimmed).matches()) {
            errors.add(new FieldError("upiId", "INVALID_UPI_ID",
                    "Please enter a valid UPI ID (for example: name@okaxis)."));
        }
    }

    private static void checkPassword(String password, List<FieldError> errors) {
        if (password == null || password.length() < 8) {
            errors.add(new FieldError("password", "WEAK_PASSWORD",
                    "Password must be at least 8 characters long and include at least one letter and one digit."));
            return;
        }
        boolean hasLetter = password.chars().anyMatch(Character::isLetter);
        boolean hasDigit = password.chars().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            errors.add(new FieldError("password", "WEAK_PASSWORD",
                    "Password must contain at least one letter and one digit."));
        }
    }
}
