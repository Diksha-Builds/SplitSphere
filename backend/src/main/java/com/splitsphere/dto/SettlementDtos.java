package com.splitsphere.dto;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public final class SettlementDtos {

    private SettlementDtos() {
    }

    public static class AllocationRequestItem {
        public Integer splitId;
        public String allocationRole;
        public BigDecimal allocatedAmount;
    }

    public static class CreateSettlementRequest {
        public Integer payerId; // optional; if supplied must match session user
        public Integer payeeId;
        public BigDecimal amount;
        public String paymentMethod;
        public String transactionRef;
        public String paidDate;
        public String sourceType;
        public String payerNotes;
        public List<AllocationRequestItem> allocations;
    }

    public static class ReviewSettlementRequest {
        public String reviewNote;
    }

    public static class AllocationResponse {
        public long allocationId;
        public int settlementId;
        public int splitId;
        public Integer expenseId;
        public String expenseDescription;
        public String allocationRole;
        public BigDecimal allocatedAmount;
        public String allocationStatus;
        public Integer debtorUserId;
        public String debtorName;
        public Integer creditorUserId;
        public String creditorName;
    }

    public static class SettlementResponse {
        public int settlementId;
        public int householdId;
        public int payerId;
        public String payerName;
        public int payeeId;
        public String payeeName;
        public BigDecimal amount;
        public String paymentMethod;
        public String transactionRef;
        public String sourceType;
        public String status;
        public String payerNotes;
        public String paidDate;
        public Integer reviewedBy;
        public String reviewedByName;
        public String reviewNote;
        public Timestamp reviewedAt;
        public Timestamp createdAt;
        public Timestamp updatedAt;
        public String latestProofStatus;
        public List<AllocationResponse> allocations;
        public List<PaymentProofDtos.ProofResponse> proofs;
    }

    public static class OpenSplitObligation {
        public int splitId;
        public int expenseId;
        public String description;
        public String expenseDate;
        public int debtorUserId;
        public String debtorName;
        public int creditorUserId;
        public String creditorName;
        public BigDecimal originalShare;
        public BigDecimal verifiedAllocated;
        public BigDecimal unverifiedAllocated;
        public BigDecimal remainingAvailableToAllocate;
        public BigDecimal officialOutstanding;
    }

    public static class PairwiseSummary {
        public int fromUserId;
        public String fromName;
        public int toUserId;
        public String toName;
        public BigDecimal verifiedOutstanding;
        public BigDecimal pendingVerification;
    }

    public static class MemberBalanceSummary {
        public int userId;
        public String fullName;
        public BigDecimal totalOwedToUser;
        public BigDecimal totalUserOwes;
        public BigDecimal netBalance;
    }

    public static class ObligationsResponse {
        public List<OpenSplitObligation> openSplits;
        public List<PairwiseSummary> pairwiseSummary;
        public List<MemberBalanceSummary> memberBalances;
    }

    public static class SplitAllocationTotals {
        public int splitId;
        public BigDecimal verifiedAllocated;
        public BigDecimal unverifiedAllocated;

        public SplitAllocationTotals(int splitId, BigDecimal verifiedAllocated, BigDecimal unverifiedAllocated) {
            this.splitId = splitId;
            this.verifiedAllocated = verifiedAllocated;
            this.unverifiedAllocated = unverifiedAllocated;
        }
    }
}
