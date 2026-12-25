package com.splitsphere.dto;

import java.sql.Timestamp;
import java.util.List;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public static class NotificationItem {
        public int notificationId;
        public int householdId;
        public String notificationType;
        public String title;
        public String message;
        public Integer expenseId;
        public Integer budgetId;
        public Integer settlementId;
        public boolean isRead;
        public Timestamp readAt;
        public Timestamp createdAt;
    }

    public static class NotificationPageResponse {
        public List<NotificationItem> items;
        public int page;
        public int size;
        public long totalItems;
        public int totalPages;
        public int unreadCount;
    }

    public static class UnreadCountResponse {
        public int unreadCount;

        public UnreadCountResponse(int unreadCount) {
            this.unreadCount = unreadCount;
        }
    }

    public static class MarkAllReadResponse {
        public int markedCount;

        public MarkAllReadResponse(int markedCount) {
            this.markedCount = markedCount;
        }
    }
}
