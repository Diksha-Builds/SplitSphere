package com.splitsphere.dto;

/**
 * Grouped DTOs for Authentication endpoints (/api/v1/auth/*).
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

    public static class AuthUserResponse {
        public final int userId;
        public final String fullName;
        public final String email;
        public final ActiveHouseholdSummary activeHousehold;

        public AuthUserResponse(int userId, String fullName, String email, ActiveHouseholdSummary activeHousehold) {
            this.userId = userId;
            this.fullName = fullName;
            this.email = email;
            this.activeHousehold = activeHousehold;
        }
    }
}
