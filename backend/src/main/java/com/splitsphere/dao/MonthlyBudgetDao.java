package com.splitsphere.dao;

import com.splitsphere.model.MonthlyBudget;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class MonthlyBudgetDao {

    public Optional<MonthlyBudget> findByHouseholdAndPeriod(
            Connection conn, int householdId, int year, int month) throws SQLException {
        String sql = "SELECT budget_id, household_id, budget_year, budget_month, budget_amount, "
                   + "exceeded_event_active, last_exceeded_notified_at, updated_by, created_at, updated_at "
                   + "FROM monthly_budgets "
                   + "WHERE household_id = ? AND budget_year = ? AND budget_month = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, year);
            ps.setInt(3, month);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<MonthlyBudget> findByHouseholdAndPeriodForUpdate(
            Connection conn, int householdId, int year, int month) throws SQLException {
        String sql = "SELECT budget_id, household_id, budget_year, budget_month, budget_amount, "
                   + "exceeded_event_active, last_exceeded_notified_at, updated_by, created_at, updated_at "
                   + "FROM monthly_budgets "
                   + "WHERE household_id = ? AND budget_year = ? AND budget_month = ? "
                   + "FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, year);
            ps.setInt(3, month);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public int insert(
            Connection conn, int householdId, int year, int month,
            BigDecimal amount, int updatedBy) throws SQLException {
        String sql = "INSERT INTO monthly_budgets "
                   + "(household_id, budget_year, budget_month, budget_amount, exceeded_event_active, updated_by) "
                   + "VALUES (?, ?, ?, ?, FALSE, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, householdId);
            ps.setInt(2, year);
            ps.setInt(3, month);
            ps.setBigDecimal(4, amount);
            ps.setInt(5, updatedBy);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating monthly budget failed, no generated budget_id returned.");
            }
        }
    }

    public void updateAmount(
            Connection conn, int budgetId, BigDecimal amount, int updatedBy) throws SQLException {
        String sql = "UPDATE monthly_budgets SET budget_amount = ?, updated_by = ? WHERE budget_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, amount);
            ps.setInt(2, updatedBy);
            ps.setInt(3, budgetId);
            ps.executeUpdate();
        }
    }

    public void updateExceededState(
            Connection conn, int budgetId, boolean exceededActive, boolean updateNotifiedAt) throws SQLException {
        String sql = updateNotifiedAt
                ? "UPDATE monthly_budgets SET exceeded_event_active = ?, last_exceeded_notified_at = CURRENT_TIMESTAMP WHERE budget_id = ?"
                : "UPDATE monthly_budgets SET exceeded_event_active = ? WHERE budget_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, exceededActive);
            ps.setInt(2, budgetId);
            ps.executeUpdate();
        }
    }

    /**
     * Returns a map of "YYYY-MM" -> budget_amount for all budgets in the specified period range.
     */
    public Map<String, BigDecimal> findAmountsInRange(
            Connection conn, int householdId, int startKey, int endKey) throws SQLException {
        String sql = "SELECT budget_year, budget_month, budget_amount "
                   + "FROM monthly_budgets "
                   + "WHERE household_id = ? "
                   + "  AND (budget_year * 100 + budget_month) BETWEEN ? AND ?";
        Map<String, BigDecimal> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, startKey);
            ps.setInt(3, endKey);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String key = String.format("%04d-%02d", rs.getInt("budget_year"), rs.getInt("budget_month"));
                    map.put(key, rs.getBigDecimal("budget_amount"));
                }
            }
        }
        return map;
    }

    private MonthlyBudget mapRow(ResultSet rs) throws SQLException {
        MonthlyBudget b = new MonthlyBudget();
        b.setBudgetId(rs.getInt("budget_id"));
        b.setHouseholdId(rs.getInt("household_id"));
        b.setBudgetYear(rs.getInt("budget_year"));
        b.setBudgetMonth(rs.getInt("budget_month"));
        b.setBudgetAmount(rs.getBigDecimal("budget_amount"));
        b.setExceededEventActive(rs.getBoolean("exceeded_event_active"));
        b.setLastExceededNotifiedAt(rs.getTimestamp("last_exceeded_notified_at"));
        b.setUpdatedBy(rs.getInt("updated_by"));
        b.setCreatedAt(rs.getTimestamp("created_at"));
        b.setUpdatedAt(rs.getTimestamp("updated_at"));
        return b;
    }
}
