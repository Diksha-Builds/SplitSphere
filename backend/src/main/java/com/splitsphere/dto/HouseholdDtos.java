package com.splitsphere.dto;

import java.sql.Timestamp;

/**
 * Grouped DTOs for M1 Household endpoints (/api/v1/households/*).
 */
public final class HouseholdDtos {

    private HouseholdDtos() {
    }

    public static class CreateHouseholdRequest {
        public String householdName;
        public String address;
    }

    public static class UpdateHouseholdRequest {
        public String householdName;
        public String address;
    }

    public static class JoinHouseholdRequest {
        public String inviteCode;
    }

    public static class AddMemberRequest {
        public String email;
    }

    public static class TransferAdminRequest {
        public Integer newAdminUserId;
    }

    public static class CreateInvitationRequest {
        public Integer maxUses;
        public Integer expiresInDays;
    }

    public static class HouseholdResponse {
        public int householdId;
        public String householdName;
        public String address;
        public String currencyCode;
        public int createdBy;
        public int memberCount;
        public String myRole;
        public boolean isActive;
    }

    public static class JoinHouseholdResponse {
        public int householdId;
        public String householdName;
        public String myRole;

        public JoinHouseholdResponse(int householdId, String householdName, String myRole) {
            this.householdId = householdId;
            this.householdName = householdName;
            this.myRole = myRole;
        }
    }

    public static class MemberResponse {
        public int memberId;
        public int userId;
        public String fullName;
        public String email;
        public String upiId;
        public String role;
        public String status;
        public Timestamp joinedAt;
        public Timestamp leftAt;
        public java.math.BigDecimal userOwes;
        public java.math.BigDecimal owedToUser;
        public java.math.BigDecimal netBalance;
        public int pendingSettlementCount;
        public boolean isSettled;
    }

    public static class MemberStatusResponse {
        public int userId;
        public String status;

        public MemberStatusResponse(int userId, String status) {
            this.userId = userId;
            this.status = status;
        }
    }

    public static class LeaveHouseholdResponse {
        public int userId;
        public String status;
        public boolean householdArchived;

        public LeaveHouseholdResponse(int userId, String status, boolean householdArchived) {
            this.userId = userId;
            this.status = status;
            this.householdArchived = householdArchived;
        }
    }

    public static class TransferAdminResponse {
        public int previousAdminUserId;
        public int newAdminUserId;

        public TransferAdminResponse(int previousAdminUserId, int newAdminUserId) {
            this.previousAdminUserId = previousAdminUserId;
            this.newAdminUserId = newAdminUserId;
        }
    }

    public static class InvitationResponse {
        public int invitationId;
        public String inviteCode;
        public boolean isActive;
        public Integer maxUses;
        public int usedCount;
        public Timestamp expiresAt;
    }

    public static class RevokeInvitationResponse {
        public int invitationId;
        public boolean isActive;

        public RevokeInvitationResponse(int invitationId, boolean isActive) {
            this.invitationId = invitationId;
            this.isActive = isActive;
        }
    }
}
