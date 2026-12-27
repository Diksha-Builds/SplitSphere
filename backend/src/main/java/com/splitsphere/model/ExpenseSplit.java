
package com.splitsphere.model;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class ExpenseSplit {

    public static final String SETTLEMENT_SELF_PAID = "SELF_PAID";
    public static final String SETTLEMENT_UNSETTLED = "UNSETTLED";

    private int splitId;
    private int expenseId;
    private int userId;
    private BigDecimal inputValue;
    private BigDecimal shareAmount;
    private String settlementFlag;
    private Timestamp createdAt;

    // Convenience field populated by JOIN queries.
    private String userName;

    public int getSplitId() { return splitId; }
    public void setSplitId(int splitId) { this.splitId = splitId; }

    public int getExpenseId() { return expenseId; }
    public void setExpenseId(int expenseId) { this.expenseId = expenseId; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public BigDecimal getInputValue() { return inputValue; }
    public void setInputValue(BigDecimal inputValue) { this.inputValue = inputValue; }

    public BigDecimal getShareAmount() { return shareAmount; }
    public void setShareAmount(BigDecimal shareAmount) { this.shareAmount = shareAmount; }

    public String getSettlementFlag() { return settlementFlag; }
    public void setSettlementFlag(String settlementFlag) {
        this.settlementFlag = settlementFlag;
    }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
}
