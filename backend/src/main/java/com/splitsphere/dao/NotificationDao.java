package com.splitsphere.dao;

import com.splitsphere.model.Notification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Minimal Phase 1 insert-only DAO for notifications (used for ADMIN_TRANSFERRED alerts).
 * Full M8 notification endpoints will be implemented in a later phase.
 */
public class NotificationDao {

    public void insert(Connection conn, Notification notification) throws SQLException {
        String sql = "INSERT INTO notifications "
                   + "(household_id, recipient_id, notification_type, title, message, expense_id, budget_id, settlement_id) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notification.getHouseholdId());
            ps.setInt(2, notification.getRecipientId());
            ps.setString(3, notification.getNotificationType());
            ps.setString(4, notification.getTitle());
            ps.setString(5, notification.getMessage());
            setNullableInt(ps, 6, notification.getExpenseId());
            setNullableInt(ps, 7, notification.getBudgetId());
            setNullableInt(ps, 8, notification.getSettlementId());
            ps.executeUpdate();
        }
    }

    private void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }
}
