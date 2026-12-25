package com.splitsphere.model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class MonthlyBudget {

    private int budgetId;
    private int householdId;
    private int budgetYear;
    private int budgetMonth;
    private BigDecimal budgetAmount;
    private boolean exceededEventActive;
    private Timestamp lastExceededNotifiedAt;
    private int updatedBy;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    public int getBudgetId() { return budgetId; }
    public void setBudgetId(int budgetId) { this.budgetId = budgetId; }

    public int getHouseholdId() { return householdId; }
    public void setHouseholdId(int householdId) { this.householdId = householdId; }

    public int getBudgetYear() { return budgetYear; }
    public void setBudgetYear(int budgetYear) { this.budgetYear = budgetYear; }

    public int getBudgetMonth() { return budgetMonth; }
    public void setBudgetMonth(int budgetMonth) { this.budgetMonth = budgetMonth; }

    public BigDecimal getBudgetAmount() { return budgetAmount; }
    public void setBudgetAmount(BigDecimal budgetAmount) { this.budgetAmount = budgetAmount; }

    public boolean isExceededEventActive() { return exceededEventActive; }
    public void setExceededEventActive(boolean exceededEventActive) { this.exceededEventActive = exceededEventActive; }

    public Timestamp getLastExceededNotifiedAt() { return lastExceededNotifiedAt; }
    public void setLastExceededNotifiedAt(Timestamp lastExceededNotifiedAt) {
        this.lastExceededNotifiedAt = lastExceededNotifiedAt;
    }

    public int getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(int updatedBy) { this.updatedBy = updatedBy; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }
}
