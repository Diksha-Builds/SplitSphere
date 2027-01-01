
package com.splitsphere.model;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;

public class Expense {

    public static final String TYPE_REGULAR = "REGULAR";
    public static final String TYPE_ADJUSTMENT = "ADJUSTMENT";

    public static final String MODULE_M2_STANDARD = "M2_STANDARD";
    public static final String MODULE_M3_FAIRNESS = "M3_FAIRNESS";

    private int expenseId;
    private int householdId;
    private int createdBy;
    private int paidBy;
    private String expenseType;
    private Integer referenceExpenseId;
    private String description;
    private String category;
    private BigDecimal totalAmount;
    private String splitModule;
    private String splitMethod;
    private Integer criterionId;
    private Date expenseDate;
    private String notes;
    private boolean deleted;
    private Timestamp deletedAt;
    private Integer deletedBy;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    // Joined display fields (not persisted directly in expenses table)
    private String paidByName;
    private String createdByName;
    private String criterionName;
    private String unitLabel;

    public int getExpenseId() { return expenseId; }
    public void setExpenseId(int expenseId) { this.expenseId = expenseId; }

    public int getHouseholdId() { return householdId; }
    public void setHouseholdId(int householdId) { this.householdId = householdId; }

    public int getCreatedBy() { return createdBy; }
    public void setCreatedBy(int createdBy) { this.createdBy = createdBy; }

    public int getPaidBy() { return paidBy; }
    public void setPaidBy(int paidBy) { this.paidBy = paidBy; }

    public String getExpenseType() { return expenseType; }
    public void setExpenseType(String expenseType) { this.expenseType = expenseType; }

    public Integer getReferenceExpenseId() { return referenceExpenseId; }
    public void setReferenceExpenseId(Integer referenceExpenseId) {
        this.referenceExpenseId = referenceExpenseId;
    }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

    public String getSplitModule() { return splitModule; }
    public void setSplitModule(String splitModule) { this.splitModule = splitModule; }

    public String getSplitMethod() { return splitMethod; }
    public void setSplitMethod(String splitMethod) { this.splitMethod = splitMethod; }

    public Integer getCriterionId() { return criterionId; }
    public void setCriterionId(Integer criterionId) { this.criterionId = criterionId; }

    public Date getExpenseDate() { return expenseDate; }
    public void setExpenseDate(Date expenseDate) { this.expenseDate = expenseDate; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }

    public Timestamp getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Timestamp deletedAt) { this.deletedAt = deletedAt; }

    public Integer getDeletedBy() { return deletedBy; }
    public void setDeletedBy(Integer deletedBy) { this.deletedBy = deletedBy; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public String getPaidByName() { return paidByName; }
    public void setPaidByName(String paidByName) { this.paidByName = paidByName; }

    public String getCreatedByName() { return createdByName; }
    public void setCreatedByName(String createdByName) { this.createdByName = createdByName; }

    public String getCriterionName() { return criterionName; }
    public void setCriterionName(String criterionName) { this.criterionName = criterionName; }

    public String getUnitLabel() { return unitLabel; }
    public void setUnitLabel(String unitLabel) { this.unitLabel = unitLabel; }
}
