package com.splitsphere.model;

import java.sql.Timestamp;

public class Notification {

    public static final String TYPE_EXPENSE_ADDED = "EXPENSE_ADDED";
    public static final String TYPE_BUDGET_EXCEEDED = "BUDGET_EXCEEDED";
    public static final String TYPE_SETTLEMENT_PENDING = "SETTLEMENT_PENDING";
    public static final String TYPE_SETTLEMENT_VERIFIED = "SETTLEMENT_VERIFIED";
    public static final String TYPE_SETTLEMENT_REJECTED = "SETTLEMENT_REJECTED";
    public static final String TYPE_ADMIN_TRANSFERRED = "ADMIN_TRANSFERRED";

    private int notificationId;
    private int householdId;
    private int recipientId;
    private String notificationType;
    private String title;
    private String message;
    private Integer expenseId;
    private Integer budgetId;
    private Integer settlementId;
    private boolean read;
    private Timestamp readAt;
    private Timestamp createdAt;

    public Notification() {
    }

    public Notification(int householdId, int recipientId, String notificationType, String title, String message) {
        this.householdId = householdId;
        this.recipientId = recipientId;
        this.notificationType = notificationType;
        this.title = title;
        this.message = message;
    }

    public int getNotificationId() { return notificationId; }
    public void setNotificationId(int notificationId) { this.notificationId = notificationId; }

    public int getHouseholdId() { return householdId; }
    public void setHouseholdId(int householdId) { this.householdId = householdId; }

    public int getRecipientId() { return recipientId; }
    public void setRecipientId(int recipientId) { this.recipientId = recipientId; }

    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public Integer getExpenseId() { return expenseId; }
    public void setExpenseId(Integer expenseId) { this.expenseId = expenseId; }

    public Integer getBudgetId() { return budgetId; }
    public void setBudgetId(Integer budgetId) { this.budgetId = budgetId; }

    public Integer getSettlementId() { return settlementId; }
    public void setSettlementId(Integer settlementId) { this.settlementId = settlementId; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }

    public Timestamp getReadAt() { return readAt; }
    public void setReadAt(Timestamp readAt) { this.readAt = readAt; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}
