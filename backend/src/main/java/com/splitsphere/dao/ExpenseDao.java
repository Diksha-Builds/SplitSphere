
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
     * Inserts one participant's allocation and returns its generated split_id.
     */
    public int insertSplitReturningId(Connection conn, ExpenseSplit split) throws SQLException {
        String sql =
                "INSERT INTO expense_splits "
              + "(expense_id, user_id, input_value, share_amount, settlement_flag) "
              + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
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
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating expense split failed, no generated split_id returned.");
            }
        }
    }


    /**
     * Checks whether any settlement allocation references this expense's splits.
     * We check all statuses to preserve settlement history and foreign keys.
     */
    /**
     * Checks whether any active or verified settlement allocation references this expense's splits.
     * Cancelled and rejected allocations do not block soft-deletion.
     */
    public boolean hasActiveOrVerifiedAllocations(
            Connection conn,
            int expenseId) throws SQLException {

        String sql =
                "SELECT COUNT(*) "
              + "FROM settlement_allocations sa "
              + "JOIN expense_splits es ON es.split_id = sa.split_id "
              + "WHERE es.expense_id = ? "
              + "  AND sa.allocation_status IN ('AWAITING_PROOF', 'PENDING', 'VERIFIED')";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, expenseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    /**
     * Checks whether any non-deleted adjustment references this expense.
     */
    public boolean hasActiveAdjustments(
            Connection conn,
            int householdId,
            int expenseId) throws SQLException {
        String sql =
                "SELECT 1 FROM expenses "
              + "WHERE household_id = ? "
              + "  AND reference_expense_id = ? "
              + "  AND expense_type = 'ADJUSTMENT' "
              + "  AND is_deleted = FALSE "
              + "LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, expenseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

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
              + "total_amount = ?, split_method = ?, criterion_id = ?, "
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

            if (expense.getCriterionId() == null) {
                ps.setNull(6, Types.INTEGER);
            } else {
                ps.setInt(6, expense.getCriterionId());
            }

            ps.setDate(7, expense.getExpenseDate());

            if (expense.getNotes() == null) {
                ps.setNull(8, Types.VARCHAR);
            } else {
                ps.setString(8, expense.getNotes());
            }

            ps.setInt(9, expense.getExpenseId());
            ps.setInt(10, expense.getHouseholdId());

            return ps.executeUpdate() > 0;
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

        String sql = expenseSelectBase()
              + "WHERE e.household_id = ? AND e.expense_id = ? "
              + "AND e.is_deleted = FALSE";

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
        return findAllByHousehold(conn, householdId, (List<HouseholdMemberDao.MembershipPeriod>) null);
    }

    /**
     * Appends an exact multi-period membership date window clause `(col BETWEEN joined AND left OR ...)`
     * for read-only historical views. If periods is empty, appends `1 = 0` (fail-closed).
     */
    public static void appendPeriodWindow(
            StringBuilder sql,
            List<Object> params,
            String timestampColumn,
            List<HouseholdMemberDao.MembershipPeriod> periods) {
        if (periods == null) {
            return;
        }
        if (periods.isEmpty()) {
            sql.append("AND 1 = 0 ");
            return;
        }
        sql.append("AND (");
        for (int i = 0; i < periods.size(); i++) {
            if (i > 0) {
                sql.append(" OR ");
            }
            sql.append("(").append(timestampColumn).append(" >= ? AND ").append(timestampColumn).append(" <= ?)");
            params.add(periods.get(i).joinedAt());
            params.add(periods.get(i).leftAt());
        }
        sql.append(") ");
    }

    public static boolean isTimestampInPeriods(
            java.sql.Timestamp ts,
            List<HouseholdMemberDao.MembershipPeriod> periods) {
        if (periods == null) {
            return true;
        }
        for (HouseholdMemberDao.MembershipPeriod p : periods) {
            if (p.contains(ts)) {
                return true;
            }
        }
        return false;
    }

    public List<Expense> findAllByHousehold(
            Connection conn,
            int householdId,
            List<HouseholdMemberDao.MembershipPeriod> periods) throws SQLException {

        StringBuilder sql = new StringBuilder(expenseSelectBase())
                .append("WHERE e.household_id = ? AND e.is_deleted = FALSE ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);
        appendPeriodWindow(sql, params, "e.created_at", periods);
        sql.append("ORDER BY e.expense_date DESC, e.created_at DESC, e.expense_id DESC");

        List<Expense> expenses = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expenses.add(mapExpenseRow(rs));
                }
            }
        }
        return expenses;
    }

    public List<Expense> findAllByHousehold(
            Connection conn,
            int householdId,
            java.sql.Timestamp createdBefore) throws SQLException {

        StringBuilder sql = new StringBuilder(expenseSelectBase())
                .append("WHERE e.household_id = ? AND e.is_deleted = FALSE ");
        if (createdBefore != null) {
            sql.append("AND e.created_at <= ? ");
        }
        sql.append("ORDER BY e.expense_date DESC, e.created_at DESC, e.expense_id DESC");

        List<Expense> expenses = new ArrayList<>();

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            ps.setInt(1, householdId);
            if (createdBefore != null) {
                ps.setTimestamp(2, createdBefore);
            }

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

    private String expenseSelectBase() {
        return "SELECT e.expense_id, e.household_id, e.created_by, e.paid_by, "
             + "e.expense_type, e.reference_expense_id, e.description, e.category, "
             + "e.total_amount, e.split_module, e.split_method, e.criterion_id, "
             + "e.expense_date, e.notes, e.is_deleted, e.deleted_at, e.deleted_by, "
             + "e.created_at, e.updated_at, "
             + "pu.full_name AS paid_by_name, "
             + "cu.full_name AS created_by_name, "
             + "fc.criterion_name, fc.unit_label "
             + "FROM expenses e "
             + "LEFT JOIN users pu ON pu.user_id = e.paid_by "
             + "LEFT JOIN users cu ON cu.user_id = e.created_by "
             + "LEFT JOIN fairness_criteria fc ON fc.criterion_id = e.criterion_id ";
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
        expense.setPaidByName(safeGetString(rs, "paid_by_name"));
        expense.setCreatedByName(safeGetString(rs, "created_by_name"));
        expense.setCriterionName(safeGetString(rs, "criterion_name"));
        expense.setUnitLabel(safeGetString(rs, "unit_label"));

        return expense;
    }

    private String safeGetString(ResultSet rs, String col) {
        try {
            return rs.getString(col);
        } catch (SQLException ignored) {
            return null;
        }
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

    // =========================================================================
    // Additional read/aggregation methods for M3, M4, M7, M9
    // =========================================================================

    public Optional<Expense> findByIdIncludingDeleted(
            Connection conn, int householdId, int expenseId) throws SQLException {
        String sql =
                "SELECT expense_id, household_id, created_by, paid_by, "
              + "expense_type, reference_expense_id, description, category, "
              + "total_amount, split_module, split_method, criterion_id, "
              + "expense_date, notes, is_deleted, deleted_at, deleted_by, "
              + "created_at, updated_at "
              + "FROM expenses "
              + "WHERE household_id = ? AND expense_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, expenseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapExpenseRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Expense> findByIdForUpdate(
            Connection conn, int householdId, int expenseId) throws SQLException {
        String sql =
                "SELECT expense_id, household_id, created_by, paid_by, "
              + "expense_type, reference_expense_id, description, category, "
              + "total_amount, split_module, split_method, criterion_id, "
              + "expense_date, notes, is_deleted, deleted_at, deleted_by, "
              + "created_at, updated_at "
              + "FROM expenses "
              + "WHERE household_id = ? AND expense_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, expenseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapExpenseRow(rs)) : Optional.empty();
            }
        }
    }

    public List<Expense> findAdjustmentsByReferenceId(
            Connection conn, int householdId, int referenceExpenseId) throws SQLException {
        String sql =
                "SELECT expense_id, household_id, created_by, paid_by, "
              + "expense_type, reference_expense_id, description, category, "
              + "total_amount, split_module, split_method, criterion_id, "
              + "expense_date, notes, is_deleted, deleted_at, deleted_by, "
              + "created_at, updated_at "
              + "FROM expenses "
              + "WHERE household_id = ? AND reference_expense_id = ? "
              + "  AND expense_type = 'ADJUSTMENT' AND is_deleted = FALSE "
              + "ORDER BY created_at ASC, expense_id ASC";
        List<Expense> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, referenceExpenseId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapExpenseRow(rs));
                }
            }
        }
        return list;
    }

    public List<Expense> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            int offset,
            int limit) throws SQLException {
        return findByHouseholdFiltered(
                conn, householdId, year, month, category, splitModule, paidBy, includeDeleted,
                (List<HouseholdMemberDao.MembershipPeriod>) null, offset, limit);
    }

    public List<Expense> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            List<HouseholdMemberDao.MembershipPeriod> periods,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(expenseSelectBase())
                .append("WHERE e.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);

        if (!includeDeleted) {
            sql.append("AND e.is_deleted = FALSE ");
        }
        appendPeriodWindow(sql, params, "e.created_at", periods);
        if (year != null) {
            sql.append("AND YEAR(e.expense_date) = ? ");
            params.add(year);
        }
        if (month != null) {
            sql.append("AND MONTH(e.expense_date) = ? ");
            params.add(month);
        }
        if (category != null) {
            sql.append("AND e.category = ? ");
            params.add(category);
        }
        if (splitModule != null) {
            sql.append("AND e.split_module = ? ");
            params.add(splitModule);
        }
        if (paidBy != null) {
            sql.append("AND e.paid_by = ? ");
            params.add(paidBy);
        }

        sql.append("ORDER BY e.expense_date DESC, e.created_at DESC, e.expense_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Expense> expenses = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expenses.add(mapExpenseRow(rs));
                }
            }
        }
        return expenses;
    }

    public List<Expense> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            java.sql.Timestamp createdBefore,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(expenseSelectBase())
                .append("WHERE e.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);

        if (!includeDeleted) {
            sql.append("AND e.is_deleted = FALSE ");
        }
        if (createdBefore != null) {
            sql.append("AND e.created_at <= ? ");
            params.add(createdBefore);
        }
        if (year != null) {
            sql.append("AND YEAR(e.expense_date) = ? ");
            params.add(year);
        }
        if (month != null) {
            sql.append("AND MONTH(e.expense_date) = ? ");
            params.add(month);
        }
        if (category != null) {
            sql.append("AND e.category = ? ");
            params.add(category);
        }
        if (splitModule != null) {
            sql.append("AND e.split_module = ? ");
            params.add(splitModule);
        }
        if (paidBy != null) {
            sql.append("AND e.paid_by = ? ");
            params.add(paidBy);
        }

        sql.append("ORDER BY e.expense_date DESC, e.created_at DESC, e.expense_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Expense> expenses = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    expenses.add(mapExpenseRow(rs));
                }
            }
        }
        return expenses;
    }

    /**
     * Sums active non-deleted expenses (REGULAR and ADJUSTMENT) for a household in a given year/month.
     * Adjustment records carry the original expense's expense_date, so they attribute automatically
     * to the original expense's month.
     */
    public java.math.BigDecimal sumMonthlySpend(
            Connection conn, int householdId, int year, int month) throws SQLException {
        String sql =
                "SELECT COALESCE(SUM(total_amount), 0.00) AS total_spent "
              + "FROM expenses "
              + "WHERE household_id = ? "
              + "  AND is_deleted = FALSE "
              + "  AND YEAR(expense_date) = ? "
              + "  AND MONTH(expense_date) = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, year);
            ps.setInt(3, month);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    java.math.BigDecimal val = rs.getBigDecimal("total_spent");
                    return val == null ? java.math.BigDecimal.ZERO.setScale(2) : val.setScale(2, java.math.RoundingMode.HALF_UP);
                }
                return java.math.BigDecimal.ZERO.setScale(2);
            }
        }
    }

    /**
     * Returns category -> total_spent for active non-deleted expenses in the specified year/month.
     */
    public java.util.Map<String, java.math.BigDecimal> sumMonthlySpendByCategory(
            Connection conn, int householdId, int year, int month) throws SQLException {
        String sql =
                "SELECT category, COALESCE(SUM(total_amount), 0.00) AS total_spent "
              + "FROM expenses "
              + "WHERE household_id = ? "
              + "  AND is_deleted = FALSE "
              + "  AND YEAR(expense_date) = ? "
              + "  AND MONTH(expense_date) = ? "
              + "GROUP BY category";
        java.util.Map<String, java.math.BigDecimal> map = new java.util.HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, year);
            ps.setInt(3, month);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    map.put(rs.getString("category"),
                            rs.getBigDecimal("total_spent").setScale(2, java.math.RoundingMode.HALF_UP));
                }
            }
        }
        return map;
    }

    /**
     * Returns "YYYY-MM" -> total_spent for active non-deleted expenses across an inclusive date range.
     */
    public java.util.Map<String, java.math.BigDecimal> sumSpendByMonthRange(
            Connection conn, int householdId, java.sql.Date startDate, java.sql.Date endDate) throws SQLException {
        String sql =
                "SELECT YEAR(expense_date) AS yr, MONTH(expense_date) AS mo, "
              + "COALESCE(SUM(total_amount), 0.00) AS total_spent "
              + "FROM expenses "
              + "WHERE household_id = ? "
              + "  AND is_deleted = FALSE "
              + "  AND expense_date BETWEEN ? AND ? "
              + "GROUP BY YEAR(expense_date), MONTH(expense_date)";
        java.util.Map<String, java.math.BigDecimal> map = new java.util.HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setDate(2, startDate);
            ps.setDate(3, endDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String key = String.format("%04d-%02d", rs.getInt("yr"), rs.getInt("mo"));
                    map.put(key, rs.getBigDecimal("total_spent").setScale(2, java.math.RoundingMode.HALF_UP));
                }
            }
        }
        return map;
    }
}
