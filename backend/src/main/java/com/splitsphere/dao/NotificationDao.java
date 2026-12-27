package com.splitsphere.dao;

import com.splitsphere.model.Notification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO for in-app notifications (M8).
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

    public List<Notification> findByRecipientFiltered(
            Connection conn,
            int recipientId,
            boolean unreadOnly,
            String type,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT notification_id, household_id, recipient_id, notification_type, title, message, "
              + "expense_id, budget_id, settlement_id, is_read, read_at, created_at "
              + "FROM notifications WHERE recipient_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(recipientId);

        if (unreadOnly) {
            sql.append("AND is_read = FALSE ");
        }
        if (type != null) {
            sql.append("AND notification_type = ? ");
            params.add(type);
        }
        sql.append("ORDER BY created_at DESC, notification_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Notification> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public long countByRecipientFiltered(
            Connection conn, int recipientId, boolean unreadOnly, String type) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM notifications WHERE recipient_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(recipientId);
        if (unreadOnly) {
            sql.append("AND is_read = FALSE ");
        }
        if (type != null) {
            sql.append("AND notification_type = ? ");
            params.add(type);
        }
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    public int countUnread(Connection conn, int recipientId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND is_read = FALSE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipientId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public Optional<Notification> findById(Connection conn, int notificationId) throws SQLException {
        String sql = "SELECT notification_id, household_id, recipient_id, notification_type, title, message, "
                   + "expense_id, budget_id, settlement_id, is_read, read_at, created_at "
                   + "FROM notifications WHERE notification_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public boolean markAsRead(Connection conn, int notificationId, int recipientId) throws SQLException {
        String sql = "UPDATE notifications "
                   + "SET is_read = TRUE, read_at = COALESCE(read_at, CURRENT_TIMESTAMP) "
                   + "WHERE notification_id = ? AND recipient_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            ps.setInt(2, recipientId);
            return ps.executeUpdate() > 0;
        }
    }

    public int markAllAsRead(Connection conn, int recipientId) throws SQLException {
        String sql = "UPDATE notifications "
                   + "SET is_read = TRUE, read_at = CURRENT_TIMESTAMP "
                   + "WHERE recipient_id = ? AND is_read = FALSE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, recipientId);
            return ps.executeUpdate();
        }
    }

    private Notification mapRow(ResultSet rs) throws SQLException {
        Notification n = new Notification();
        n.setNotificationId(rs.getInt("notification_id"));
        n.setHouseholdId(rs.getInt("household_id"));
        n.setRecipientId(rs.getInt("recipient_id"));
        n.setNotificationType(rs.getString("notification_type"));
        n.setTitle(rs.getString("title"));
        n.setMessage(rs.getString("message"));
        n.setExpenseId(getNullableInt(rs, "expense_id"));
        n.setBudgetId(getNullableInt(rs, "budget_id"));
        n.setSettlementId(getNullableInt(rs, "settlement_id"));
        n.setRead(rs.getBoolean("is_read"));
        n.setReadAt(rs.getTimestamp("read_at"));
        n.setCreatedAt(rs.getTimestamp("created_at"));
        return n;
    }

    private Integer getNullableInt(ResultSet rs, String col) throws SQLException {
        int val = rs.getInt(col);
        return rs.wasNull() ? null : val;
    }

    private void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }
}
