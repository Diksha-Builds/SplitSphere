package com.splitsphere.service.notification;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dto.NotificationDtos;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.Notification;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class NotificationService {

    private static final Set<String> ALLOWED_TYPES = Set.of(
            Notification.TYPE_EXPENSE_ADDED,
            Notification.TYPE_BUDGET_EXCEEDED,
            Notification.TYPE_SETTLEMENT_PENDING,
            Notification.TYPE_SETTLEMENT_VERIFIED,
            Notification.TYPE_SETTLEMENT_REJECTED,
            Notification.TYPE_ADMIN_TRANSFERRED
    );

    private final NotificationDao notificationDao = new NotificationDao();

    public NotificationDtos.NotificationPageResponse listNotifications(
            int userId,
            boolean unreadOnly,
            String typeFilter,
            int page,
            int size) throws SQLException {

        String type = null;
        if (typeFilter != null && !typeFilter.isBlank()) {
            type = typeFilter.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_TYPES.contains(type)) {
                throw new ValidationException("type", "INVALID_NOTIFICATION_TYPE",
                        "Invalid notification type filter.");
            }
        }

        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            List<Notification> rows = notificationDao.findByRecipientFiltered(
                    conn, userId, unreadOnly, type, offset, safeSize);
            long total = notificationDao.countByRecipientFiltered(conn, userId, unreadOnly, type);
            int unreadCount = notificationDao.countUnread(conn, userId);

            List<NotificationDtos.NotificationItem> items = new ArrayList<>(rows.size());
            for (Notification n : rows) {
                items.add(toItem(n));
            }

            NotificationDtos.NotificationPageResponse resp = new NotificationDtos.NotificationPageResponse();
            resp.items = items;
            resp.page = safePage;
            resp.size = safeSize;
            resp.totalItems = total;
            resp.totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
            resp.unreadCount = unreadCount;
            return resp;
        }
    }

    public NotificationDtos.UnreadCountResponse getUnreadCount(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            return new NotificationDtos.UnreadCountResponse(notificationDao.countUnread(conn, userId));
        }
    }

    public NotificationDtos.NotificationItem markAsRead(int userId, int notificationId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Notification existing = notificationDao.findById(conn, notificationId)
                    .orElseThrow(() -> new NotFoundException("notificationId", "NOTIFICATION_NOT_FOUND",
                            "Notification not found."));

            if (existing.getRecipientId() != userId) {
                throw new ForbiddenException("NOTIFICATION_ACCESS_DENIED",
                        "You can only mark your own notifications as read.");
            }

            notificationDao.markAsRead(conn, notificationId, userId);
            Notification updated = notificationDao.findById(conn, notificationId).orElseThrow();
            return toItem(updated);
        }
    }

    public NotificationDtos.MarkAllReadResponse markAllAsRead(int userId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            int count = notificationDao.markAllAsRead(conn, userId);
            return new NotificationDtos.MarkAllReadResponse(count);
        }
    }

    private NotificationDtos.NotificationItem toItem(Notification n) {
        NotificationDtos.NotificationItem item = new NotificationDtos.NotificationItem();
        item.notificationId = n.getNotificationId();
        item.householdId = n.getHouseholdId();
        item.notificationType = n.getNotificationType();
        item.title = n.getTitle();
        item.message = n.getMessage();
        item.expenseId = n.getExpenseId();
        item.budgetId = n.getBudgetId();
        item.settlementId = n.getSettlementId();
        item.isRead = n.isRead();
        item.readAt = n.getReadAt();
        item.createdAt = n.getCreatedAt();
        return item;
    }
}
