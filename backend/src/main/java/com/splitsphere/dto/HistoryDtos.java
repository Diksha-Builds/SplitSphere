package com.splitsphere.dto;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public final class HistoryDtos {

    private HistoryDtos() {
    }

    public static class ActivityLogItem {
        public long logId;
        public int householdId;
        public int actorId;
        public String actorName;
        public String entityType;
        public int entityId;
        public String actionType;
        public String summary;
        public String oldValuesJson;
        public String newValuesJson;
        public Timestamp createdAt;
    }

    public static class HistoryPageResponse {
        public List<ActivityLogItem> items;
        public int page;
        public int size;
        public long totalItems;
        public int totalPages;
    }

    public static class AdjustmentParticipantInput {
        public Integer userId;
        public BigDecimal shareAmount;
        public BigDecimal inputValue;
    }

    public static class CreateAdjustmentRequest {
        public String description;
        public BigDecimal totalAmount;
        public Integer paidBy;
        public String notes;
        public List<AdjustmentParticipantInput> participants;
    }

    public static class AdjustmentSummary {
        public int expenseId;
        public int referenceExpenseId;
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public int paidBy;
        public int createdBy;
        public String expenseDate;
        public String notes;
        public Timestamp createdAt;
        public List<FairnessDtos.FairnessSplitResponse> splits;
    }

    public static class CreateAdjustmentResponse {
        public int expenseId;
        public int referenceExpenseId;
        public String expenseType;
        public String attributedExpenseDate;
        public String category;
        public BigDecimal totalAmount;
        public String notes;
        public List<FairnessDtos.FairnessSplitResponse> splits;
        public BudgetDtos.BudgetAlertSummary budgetStatus;
    }

    public static class SplitDetailResponse {
        public int splitId;
        public int userId;
        public String fullName;
        public BigDecimal inputValue;
        public BigDecimal shareAmount;
        public String settlementFlag;
        public BigDecimal verifiedAllocated;
        public BigDecimal unverifiedAllocated;
        public BigDecimal remainingDue;
    }

    public static class ExpenseDetailResponse {
        public int expenseId;
        public int householdId;
        public int createdBy;
        public String createdByName;
        public int paidBy;
        public String paidByName;
        public String expenseType;
        public Integer referenceExpenseId;
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public String splitModule;
        public String splitMethod;
        public Integer criterionId;
        public String criterionName;
        public String unitLabel;
        public String expenseDate;
        public String notes;
        public boolean isDeleted;
        public Timestamp createdAt;
        public Timestamp updatedAt;
        public boolean canEdit;
        public boolean canDelete;
        public boolean canAdjust;
        public String lockReason;
        public List<SplitDetailResponse> splits;
        public List<AdjustmentSummary> adjustments;
    }
}
