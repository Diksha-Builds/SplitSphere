package com.splitsphere.model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class SettlementAllocation {

    public static final String ROLE_DIRECT = "DIRECT";
    public static final String ROLE_DEBTOR_OFFSET = "DEBTOR_OFFSET";
    public static final String ROLE_CREDITOR_OFFSET = "CREDITOR_OFFSET";

    private long allocationId;
    private int settlementId;
    private int splitId;
    private String allocationRole;
    private BigDecimal allocatedAmount;
    private String allocationStatus;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    // Convenience fields from JOIN queries
    private Integer expenseId;
    private String expenseDescription;
    private Integer debtorUserId;
    private String debtorName;
    private Integer creditorUserId;
    private String creditorName;

    public long getAllocationId() { return allocationId; }
    public void setAllocationId(long allocationId) { this.allocationId = allocationId; }

    public int getSettlementId() { return settlementId; }
    public void setSettlementId(int settlementId) { this.settlementId = settlementId; }

    public int getSplitId() { return splitId; }
    public void setSplitId(int splitId) { this.splitId = splitId; }

    public String getAllocationRole() { return allocationRole; }
    public void setAllocationRole(String allocationRole) { this.allocationRole = allocationRole; }

    public BigDecimal getAllocatedAmount() { return allocatedAmount; }
    public void setAllocatedAmount(BigDecimal allocatedAmount) { this.allocatedAmount = allocatedAmount; }

    public String getAllocationStatus() { return allocationStatus; }
    public void setAllocationStatus(String allocationStatus) { this.allocationStatus = allocationStatus; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Integer getExpenseId() { return expenseId; }
    public void setExpenseId(Integer expenseId) { this.expenseId = expenseId; }

    public String getExpenseDescription() { return expenseDescription; }
    public void setExpenseDescription(String expenseDescription) { this.expenseDescription = expenseDescription; }

    public Integer getDebtorUserId() { return debtorUserId; }
    public void setDebtorUserId(Integer debtorUserId) { this.debtorUserId = debtorUserId; }

    public String getDebtorName() { return debtorName; }
    public void setDebtorName(String debtorName) { this.debtorName = debtorName; }

    public Integer getCreditorUserId() { return creditorUserId; }
    public void setCreditorUserId(Integer creditorUserId) { this.creditorUserId = creditorUserId; }

    public String getCreditorName() { return creditorName; }
    public void setCreditorName(String creditorName) { this.creditorName = creditorName; }
}
