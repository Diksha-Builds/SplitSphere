package com.splitsphere.dto;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;

public final class BudgetDtos {

    private BudgetDtos() {
    }

    public static class UpsertBudgetRequest {
        public BigDecimal budgetAmount;
    }

    public static class BudgetAlertSummary {
        public BigDecimal budgetAmount;
        public BigDecimal totalSpent;
        public boolean exceeded;
        public boolean budgetAlertTriggered;

        public BudgetAlertSummary(
                BigDecimal budgetAmount,
                BigDecimal totalSpent,
                boolean exceeded,
                boolean budgetAlertTriggered) {
            this.budgetAmount = budgetAmount;
            this.totalSpent = totalSpent;
            this.exceeded = exceeded;
            this.budgetAlertTriggered = budgetAlertTriggered;
        }
    }

    public static class BudgetStatusResponse {
        public Integer budgetId;
        public int householdId;
        public int year;
        public int month;
        public BigDecimal budgetAmount;
        public BigDecimal totalSpent;
        public BigDecimal remainingAmount;
        public BigDecimal exceededAmount;
        public BigDecimal utilizationPercent;
        public boolean hasBudget;
        public boolean isExceeded;
        public boolean exceededEventActive;
        public Timestamp lastExceededNotifiedAt;
        public Integer updatedBy;
        public Timestamp updatedAt;
    }

    public static class CategoryTotal {
        public String category;
        public String label;
        public BigDecimal amount;

        public CategoryTotal(String category, BigDecimal amount) {
            this(category, category, amount);
        }

        public CategoryTotal(String category, String label, BigDecimal amount) {
            this.category = category;
            this.label = label;
            this.amount = amount;
        }
    }

    public static class MonthlyTrendPoint {
        public int year;
        public int month;
        public String label;
        public BigDecimal budgetAmount;
        public BigDecimal totalSpent;

        public MonthlyTrendPoint(
                int year,
                int month,
                String label,
                BigDecimal budgetAmount,
                BigDecimal totalSpent) {
            this.year = year;
            this.month = month;
            this.label = label;
            this.budgetAmount = budgetAmount;
            this.totalSpent = totalSpent;
        }
    }

    public static class BudgetVsActualData {
        public BigDecimal budgetAmount;
        public BigDecimal totalSpent;
        public BigDecimal remainingAmount;
        public BigDecimal exceededAmount;

        public BudgetVsActualData(
                BigDecimal budgetAmount,
                BigDecimal totalSpent,
                BigDecimal remainingAmount,
                BigDecimal exceededAmount) {
            this.budgetAmount = budgetAmount;
            this.totalSpent = totalSpent;
            this.remainingAmount = remainingAmount;
            this.exceededAmount = exceededAmount;
        }
    }

    public static class BudgetChartsResponse {
        public int year;
        public int month;
        public BudgetVsActualData budgetVsActual;
        public List<CategoryTotal> categoryBreakdown;
        public List<MonthlyTrendPoint> monthlyTrend;
    }
}
