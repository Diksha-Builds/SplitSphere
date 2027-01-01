package com.splitsphere.dao;

import com.splitsphere.dto.AuthDtos.PreferencesDto;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * DAO for persisted per-user notification preferences (user_preferences table).
 */
public class UserPreferencesDao {

    public PreferencesDto findByUserId(Connection conn, int userId) throws SQLException {
        String sql = "SELECT expense_updates, settlement_reminders, budget_alerts "
                   + "FROM user_preferences WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new PreferencesDto(
                            rs.getBoolean("expense_updates"),
                            rs.getBoolean("settlement_reminders"),
                            rs.getBoolean("budget_alerts")
                    );
                }
                return new PreferencesDto(true, true, true);
            }
        }
    }

    public void upsert(Connection conn, int userId, PreferencesDto prefs) throws SQLException {
        String sql = "INSERT INTO user_preferences (user_id, expense_updates, settlement_reminders, budget_alerts) "
                   + "VALUES (?, ?, ?, ?) "
                   + "ON DUPLICATE KEY UPDATE "
                   + "expense_updates = VALUES(expense_updates), "
                   + "settlement_reminders = VALUES(settlement_reminders), "
                   + "budget_alerts = VALUES(budget_alerts)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setBoolean(2, prefs.expenseUpdates);
            ps.setBoolean(3, prefs.settlementReminders);
            ps.setBoolean(4, prefs.budgetAlerts);
            ps.executeUpdate();
        }
    }
}
