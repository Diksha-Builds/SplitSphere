
package com.splitsphere.dto;

import java.math.BigDecimal;
import java.util.List;

public final class ExpenseDtos {

    private ExpenseDtos() {
    }

    public static class CreateExpenseRequest {
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public Integer paidBy;
        public String expenseDate;
        public String splitMethod;
        public String notes;
        public List<ParticipantInput> participants;
    }

    public static class UpdateExpenseRequest {
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public Integer paidBy;
        public String expenseDate;
        public String splitMethod;
        public Integer criterionId;
        public String notes;
        public List<ParticipantInput> participants;
    }

    public static class ParticipantInput {
        public Integer userId;
        public BigDecimal inputValue;
    }

    public static class SplitResponse {
        public int userId;
        public String fullName;
        public BigDecimal inputValue;
        public BigDecimal shareAmount;
        public String settlementFlag;

        public SplitResponse() {
        }

        public SplitResponse(
                int userId,
                String fullName,
                BigDecimal inputValue,
                BigDecimal shareAmount,
                String settlementFlag) {

            this.userId = userId;
            this.fullName = fullName;
            this.inputValue = inputValue;
            this.shareAmount = shareAmount;
            this.settlementFlag = settlementFlag;
        }
    }

    public static class CreateExpenseResponse {
        public int expenseId;
        public String splitModule;
        public String splitMethod;
        public BigDecimal totalAmount;
        public List<SplitResponse> splits;
        public BudgetDtos.BudgetAlertSummary budgetStatus;

        public CreateExpenseResponse(
                int expenseId,
                String splitModule,
                String splitMethod,
                BigDecimal totalAmount,
                List<SplitResponse> splits) {

            this.expenseId = expenseId;
            this.splitModule = splitModule;
            this.splitMethod = splitMethod;
            this.totalAmount = totalAmount;
            this.splits = splits;
        }
    }

    public static class PreviewSplitResponse {
        public BigDecimal totalAmount;
        public String splitMethod;
        public List<SplitResponse> splits;

        public PreviewSplitResponse(
                BigDecimal totalAmount,
                String splitMethod,
                List<SplitResponse> splits) {

            this.totalAmount = totalAmount;
            this.splitMethod = splitMethod;
            this.splits = splits;
        }
    }

    public static class ExpenseListItem {
        public int expenseId;
        public int householdId;
        public String expenseType;
        public Integer referenceExpenseId;
        public String description;
        public String category;
        public BigDecimal totalAmount;
        public int paidBy;
        public String paidByName;
        public int createdBy;
        public String createdByName;
        public String splitModule;
        public String splitMethod;
        public Integer criterionId;
        public String criterionName;
        public String unitLabel;
        public String expenseDate;
        public String notes;
        public boolean isDeleted;
        public java.sql.Timestamp createdAt;
        public List<SplitResponse> splits;
    }

    public static class DeleteExpenseResponse {
        public int expenseId;
        public boolean deleted;

        public DeleteExpenseResponse(int expenseId, boolean deleted) {
            this.expenseId = expenseId;
            this.deleted = deleted;
        }
    }
}
