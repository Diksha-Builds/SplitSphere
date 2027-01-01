package com.splitsphere.dto;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public final class FairnessDtos {

    private FairnessDtos() {
    }

    public static class CreateCriterionRequest {
        public String criterionType;
        public String criterionName;
        public String unitLabel;
        public String description;
    }

    public static class CriterionResponse {
        public int criterionId;
        public int householdId;
        public String criterionType;
        public String criterionName;
        public String unitLabel;
        public String description;
        public int createdBy;
        public boolean isActive;
        public Timestamp createdAt;
    }

    public static class CreateFairnessExpenseRequest {
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public Integer paidBy;
        public String expenseDate;
        public String splitMethod;
        public Integer criterionId;
        public String notes;
        public List<ExpenseDtos.ParticipantInput> participants;
    }

    public static class FairnessSplitResponse {
        public Integer splitId;
        public int userId;
        public String fullName;
        public BigDecimal inputValue;
        public BigDecimal shareAmount;
        public String settlementFlag;

        public FairnessSplitResponse() {
        }

        public FairnessSplitResponse(
                Integer splitId,
                int userId,
                String fullName,
                BigDecimal inputValue,
                BigDecimal shareAmount,
                String settlementFlag) {
            this.splitId = splitId;
            this.userId = userId;
            this.fullName = fullName;
            this.inputValue = inputValue;
            this.shareAmount = shareAmount;
            this.settlementFlag = settlementFlag;
        }
    }

    public static class CreateFairnessExpenseResponse {
        public int expenseId;
        public String expenseType;
        public String splitModule;
        public String splitMethod;
        public Integer criterionId;
        public BigDecimal totalAmount;
        public List<FairnessSplitResponse> splits;
        public BudgetDtos.BudgetAlertSummary budgetStatus;

        public CreateFairnessExpenseResponse(
                int expenseId,
                String expenseType,
                String splitModule,
                String splitMethod,
                Integer criterionId,
                BigDecimal totalAmount,
                List<FairnessSplitResponse> splits) {
            this.expenseId = expenseId;
            this.expenseType = expenseType;
            this.splitModule = splitModule;
            this.splitMethod = splitMethod;
            this.criterionId = criterionId;
            this.totalAmount = totalAmount;
            this.splits = splits;
        }
    }
}
