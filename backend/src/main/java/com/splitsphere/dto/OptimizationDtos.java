package com.splitsphere.dto;

import java.math.BigDecimal;
import java.util.List;

public final class OptimizationDtos {

    private OptimizationDtos() {
    }

    public static class SuggestedAllocation {
        public int splitId;
        public String allocationRole;
        public BigDecimal allocatedAmount;

        public SuggestedAllocation(int splitId, String allocationRole, BigDecimal allocatedAmount) {
            this.splitId = splitId;
            this.allocationRole = allocationRole;
            this.allocatedAmount = allocatedAmount;
        }
    }

    public static class RawTransfer {
        public int fromUserId;
        public String fromName;
        public int toUserId;
        public String toName;
        public BigDecimal amount;

        public RawTransfer(int fromUserId, String fromName, int toUserId, String toName, BigDecimal amount) {
            this.fromUserId = fromUserId;
            this.fromName = fromName;
            this.toUserId = toUserId;
            this.toName = toName;
            this.amount = amount;
        }
    }

    public static class OptimizedTransfer {
        public int fromUserId;
        public String fromName;
        public int toUserId;
        public String toName;
        public BigDecimal suggestedAmount;
        public List<SuggestedAllocation> suggestedAllocations;

        public OptimizedTransfer(
                int fromUserId,
                String fromName,
                int toUserId,
                String toName,
                BigDecimal suggestedAmount,
                List<SuggestedAllocation> suggestedAllocations) {
            this.fromUserId = fromUserId;
            this.fromName = fromName;
            this.toUserId = toUserId;
            this.toName = toName;
            this.suggestedAmount = suggestedAmount;
            this.suggestedAllocations = suggestedAllocations;
        }
    }

    public static class MemberNetBalance {
        public int userId;
        public String fullName;
        public BigDecimal netBalance;

        public MemberNetBalance(int userId, String fullName, BigDecimal netBalance) {
            this.userId = userId;
            this.fullName = fullName;
            this.netBalance = netBalance;
        }
    }

    public static class OptimizationResponse {
        public String algorithm;
        public boolean zeroSumVerified;
        public int rawTransactionCount;
        public int optimizedTransactionCount;
        public int transactionsSaved;
        public String heuristicNote;
        public List<MemberNetBalance> netBalances;
        public List<RawTransfer> rawTransfers;
        public List<OptimizedTransfer> optimizedTransfers;
    }
}
