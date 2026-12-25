
package com.splitsphere.dao;

import com.splitsphere.model.Expense;
import com.splitsphere.model.ExpenseSplit;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ExpenseDao {

    /**
     * Inserts an expense and returns its generated ID.
     * The caller manages the database transaction.
     */
    public int insert(Connection conn, Expense expense) throws SQLException {

        String sql =
                "INSERT INTO expenses "
              + "(household_id, created_by, paid_by, expense_type, "
              + "reference_expense_id, description, category, total_amount, "
              + "split_module, split_method, criterion_id, expense_date, notes) "
              + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (PreparedStatement ps =
                     conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setInt(1, expense.getHouseholdId());
            ps.setInt(2, expense.getCreatedBy());
            ps.setInt(3, expense.getPaidBy());
            ps.setString(4, expense.getExpenseType());

            if (expense.getReferenceExpenseId() == null) {
                ps.setNull(5, Types.INTEGER);
            } else {
                ps.setInt(5, expense.getReferenceExpenseId());
            }

            ps.setString(6, expense.getDescription());
            ps.setString(7, expense.getCategory());
            ps.setBigDecimal(8, expense.getTotalAmount());
            ps.setString(9, expense.getSplitModule());
            ps.setString(10, expense.getSplitMethod());

            if (expense.getCriterionId() == null) {
                ps.setNull(11, Types.INTEGER);
            } else {
                ps.setInt(11, expense.getCriterionId());
            }

            ps.setDate(12, expense.getExpenseDate());

            if (expense.getNotes() == null) {
                ps.setNull(13, Types.VARCHAR);
            } else {
                ps.setString(13, expense.getNotes());
            }

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }

                throw new SQLException(
                        "Creating expense failed, no generated expense_id returned."
                );
            }
        }
    }

    /**
     * Inserts one participant's allocation.
     */
    public void insertSplit(Connection conn, ExpenseSplit split) throws SQLException {

        String sql =
                "INSERT INTO expense_splits "
              + "(expense_id, user_id, input_value, share_amount, settlement_flag) "
              + "VALUES (?, ?, ?, ?, ?)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, split.getExpenseId());
            ps.setInt(2, split.getUserId());

            if (split.getInputValue() == null) {
                ps.setNull(3, Types.DECIMAL);
            } else {
                ps.setBigDecimal(3, split.getInputValue());
            }

            ps.setBigDecimal(4, split.getShareAmount());
            ps.setString(5, split.getSettlementFlag());

            ps.executeUpdate();
        }
    }


    /**
     * Checks whether any settlement allocation references this expense's splits.
     * We check all statuses to preserve settlement history and foreign keys.
     */
    public boolean hasSettlementAllocations(
            Connection conn,
            int expenseId) throws SQLException {

        String sql =
                "SELECT COUNT(*) "
              + "FROM settlement_allocations sa "
              + "JOIN expense_splits es ON es.split_id = sa.split_id "
              + "WHERE es.expense_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, expenseId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    /**
     * Updates the editable details of an existing expense.
     * The caller manages the transaction.
     */
    public boolean updateExpense(
            Connection conn,
            Expense expense) throws SQLException {

        String sql =
                "UPDATE expenses SET "
              + "paid_by = ?, description = ?, category = ?, "
              + "total_amount = ?, split_method = ?, "
              + "expense_date = ?, notes = ? "
              + "WHERE expense_id = ? "
              + "AND household_id = ? "
              + "AND is_deleted = FALSE "
              + "AND expense_type = 'REGULAR'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, expense.getPaidBy());
            ps.setString(2, expense.getDescription());
            ps.setString(3, expense.getCategory());
            ps.setBigDecimal(4, expense.getTotalAmount());
            ps.setString(5, expense.getSplitMethod());
            ps.setDate(6, expense.getExpenseDate());

            if (expense.getNotes() == null) {
                ps.setNull(7, Types.VARCHAR);
            } else {
                ps.setString(7, expense.getNotes());
            }

            ps.setInt(8, expense.getExpenseId());
            ps.setInt(9, expense.getHouseholdId());

            ps.executeUpdate();
            return true;
        }
    }

    /**
     * Removes old split rows before inserting updated allocations.
     * Call only after confirming no settlement allocations reference them.
     */
    public int deleteSplitsByExpenseId(
            Connection conn,
            int expenseId) throws SQLException {

        String sql =
                "DELETE FROM expense_splits WHERE expense_id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, expenseId);
            return ps.executeUpdate();
        }
    }

    /**
     * Soft-deletes an expense without physically removing its record.
     */
    public boolean softDelete(
            Connection conn,
            int householdId,
            int expenseId,
            int deletedBy) throws SQLException {

        String sql =
                "UPDATE expenses SET "
              + "is_deleted = TRUE, "
              + "deleted_at = CURRENT_TIMESTAMP, "
              + "deleted_by = ? "
              + "WHERE household_id = ? "
              + "AND expense_id = ? "
              + "AND is_deleted = FALSE "
              + "AND expense_type = 'REGULAR'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, deletedBy);
            ps.setInt(2, householdId);
            ps.setInt(3, expenseId);

            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Finds an active expense belonging to the specified household.
     */
    public Optional<Expense> findById(
            Connection conn,
            int householdId,
            int expenseId) throws SQLException {

        String sql =
                "SELECT expense_id, household_id, created_by, paid_by, "
              + "expense_type, reference_expense_id, description, category, "
              + "total_amount, split_module, split_method, criterion_id, "
              + "expense_date, notes, is_deleted, deleted_at, deleted_by, "
              + "created_at, updated_at "
              + "FROM expenses "
              + "WHERE household_id = ? AND expense_id = ? "
              + "AND is_deleted = FALSE";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, householdId);
            ps.setInt(2, expenseId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(mapExpenseRow(rs))
                        : Optional.empty();
            }
        }
    }

    /**
     * Finds all active expenses belonging to a household.
     * Newest expenses appear first.
     */
    public List<Expense> findAllByHousehold(
            Connection conn,
            int householdId) throws SQLException {

        String sql =
                "SELECT expense_id, household_id, created_by, paid_by, "
              + "expense_type, reference_expense_id, description, category, "
              + "total_amount, split_module, split_method, criterion_id, "
              + "expense_date, notes, is_deleted, deleted_at, deleted_by, "
              + "created_at, updated_at "
              + "FROM expenses "
              + "WHERE household_id = ? AND is_deleted = FALSE "
              + "ORDER BY expense_date DESC, created_at DESC, expense_id DESC";

        List<Expense> expenses = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, householdId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expenses.add(mapExpenseRow(rs));
                }
            }
        }

        return expenses;
    }

    /**
     * Retrieves all participant allocations for an expense,
     * including participant names.
     */
    public List<ExpenseSplit> findSplitsByExpenseId(
            Connection conn,
            int expenseId) throws SQLException {

        String sql =
                "SELECT es.split_id, es.expense_id, es.user_id, "
              + "es.input_value, es.share_amount, es.settlement_flag, "
              + "es.created_at, u.full_name "
              + "FROM expense_splits es "
              + "JOIN users u ON u.user_id = es.user_id "
              + "WHERE es.expense_id = ? "
              + "ORDER BY es.user_id ASC";

        List<ExpenseSplit> splits = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, expenseId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    splits.add(mapSplitRow(rs));
                }
            }
        }

        return splits;
    }

    private Expense mapExpenseRow(ResultSet rs) throws SQLException {

        Expense expense = new Expense();

        expense.setExpenseId(rs.getInt("expense_id"));
        expense.setHouseholdId(rs.getInt("household_id"));
        expense.setCreatedBy(rs.getInt("created_by"));
        expense.setPaidBy(rs.getInt("paid_by"));
        expense.setExpenseType(rs.getString("expense_type"));

        int referenceId = rs.getInt("reference_expense_id");
        expense.setReferenceExpenseId(
                rs.wasNull() ? null : referenceId
        );

        expense.setDescription(rs.getString("description"));
        expense.setCategory(rs.getString("category"));
        expense.setTotalAmount(rs.getBigDecimal("total_amount"));
        expense.setSplitModule(rs.getString("split_module"));
        expense.setSplitMethod(rs.getString("split_method"));

        int criterionId = rs.getInt("criterion_id");
        expense.setCriterionId(
                rs.wasNull() ? null : criterionId
        );

        expense.setExpenseDate(rs.getDate("expense_date"));
        expense.setNotes(rs.getString("notes"));
        expense.setDeleted(rs.getBoolean("is_deleted"));
        expense.setDeletedAt(rs.getTimestamp("deleted_at"));

        int deletedBy = rs.getInt("deleted_by");
        expense.setDeletedBy(
                rs.wasNull() ? null : deletedBy
        );

        expense.setCreatedAt(rs.getTimestamp("created_at"));
        expense.setUpdatedAt(rs.getTimestamp("updated_at"));

        return expense;
    }

    private ExpenseSplit mapSplitRow(ResultSet rs) throws SQLException {

        ExpenseSplit split = new ExpenseSplit();

        split.setSplitId(rs.getInt("split_id"));
        split.setExpenseId(rs.getInt("expense_id"));
        split.setUserId(rs.getInt("user_id"));
        split.setInputValue(rs.getBigDecimal("input_value"));
        split.setShareAmount(rs.getBigDecimal("share_amount"));
        split.setSettlementFlag(rs.getString("settlement_flag"));
        split.setCreatedAt(rs.getTimestamp("created_at"));
        split.setUserName(rs.getString("full_name"));

        return split;
    }
}
