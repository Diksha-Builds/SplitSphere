package com.splitsphere.dto;

import java.sql.Timestamp;
import java.util.Collections;
import java.util.List;

/**
 * Grouped DTOs for Authentication & Account endpoints (/api/v1/auth/*).
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public static class RegisterRequest {
        public String fullName;
        public String email;
        public String phone;
        public String password;
    }

    public static class LoginRequest {
        public String email;
        public String password;
    }

    public static class VerifyEmailRequest {
        public String email;
        public String otp;
    }

    public static class ResendOtpRequest {
        public String email;
    }

    public static class DeleteAccountRequest {
        public String password;
        public Boolean confirmed;
    }

    public static class DeleteAccountResponse {
        public final boolean deleted;
        public final boolean householdArchived;

        public DeleteAccountResponse(boolean deleted, boolean householdArchived) {
            this.deleted = deleted;
            this.householdArchived = householdArchived;
        }
    }

    public static class UpdateProfileRequest {
        public String fullName;
        public String email;
        public String phone;
        public String upiId;
    }

    public static class PreferencesDto {
        public boolean expenseUpdates;
        public boolean settlementReminders;
        public boolean budgetAlerts;

        public PreferencesDto() {
        }

        public PreferencesDto(boolean expenseUpdates, boolean settlementReminders, boolean budgetAlerts) {
            this.expenseUpdates = expenseUpdates;
            this.settlementReminders = settlementReminders;
            this.budgetAlerts = budgetAlerts;
        }
    }

    public static class ActiveHouseholdSummary {
        public final int householdId;
        public final String householdName;
        public final String role;

        public ActiveHouseholdSummary(int householdId, String householdName, String role) {
            this.householdId = householdId;
            this.householdName = householdName;
            this.role = role;
        }
    }

    public static class PastHouseholdSummary {
        public final int householdId;
        public final String householdName;
        public final String role;
        public final String status;
        public final Timestamp joinedAt;
        public final Timestamp leftAt;

        public PastHouseholdSummary(
                int householdId,
                String householdName,
                String role,
                String status,
                Timestamp joinedAt,
                Timestamp leftAt) {
            this.householdId = householdId;
            this.householdName = householdName;
            this.role = role;
            this.status = status;
            this.joinedAt = joinedAt;
            this.leftAt = leftAt;
        }
    }

    public static class AuthUserResponse {
        public final int userId;
        public final String fullName;
        public final String email;
        public final String phone;
        public final String upiId;
        public final boolean emailVerified;
        public final Boolean verificationRequired;
        public final Boolean emailSent;
        public final ActiveHouseholdSummary activeHousehold;
        public final List<PastHouseholdSummary> pastHouseholds;

        public AuthUserResponse(int userId, String fullName, String email, ActiveHouseholdSummary activeHousehold) {
            this(userId, fullName, email, null, null, true, null, null, activeHousehold, Collections.emptyList());
        }

        public AuthUserResponse(
                int userId,
                String fullName,
                String email,
                String phone,
                ActiveHouseholdSummary activeHousehold,
                List<PastHouseholdSummary> pastHouseholds) {
            this(userId, fullName, email, phone, null, true, null, null, activeHousehold, pastHouseholds);
        }

        public AuthUserResponse(
                int userId,
                String fullName,
                String email,
                String phone,
                String upiId,
                ActiveHouseholdSummary activeHousehold,
                List<PastHouseholdSummary> pastHouseholds) {
            this(userId, fullName, email, phone, upiId, true, null, null, activeHousehold, pastHouseholds);
        }

        public AuthUserResponse(
                int userId,
                String fullName,
                String email,
                String phone,
                String upiId,
                boolean emailVerified,
                Boolean verificationRequired,
                Boolean emailSent,
                ActiveHouseholdSummary activeHousehold,
                List<PastHouseholdSummary> pastHouseholds) {
            this.userId = userId;
            this.fullName = fullName;
            this.email = email;
            this.phone = phone;
            this.upiId = upiId;
            this.emailVerified = emailVerified;
            this.verificationRequired = verificationRequired;
            this.emailSent = emailSent;
            this.activeHousehold = activeHousehold;
            this.pastHouseholds = pastHouseholds == null ? Collections.emptyList() : pastHouseholds;
        }
    }
}
