package com.splitsphere.dao;

import com.splitsphere.dto.SettlementDtos;
import com.splitsphere.model.SettlementAllocation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SettlementAllocationDao {

    public long insert(Connection conn, SettlementAllocation a) throws SQLException {
        String sql = "INSERT INTO settlement_allocations "
                   + "(settlement_id, split_id, allocation_role, allocated_amount, allocation_status) "
                   + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, a.getSettlementId());
            ps.setInt(2, a.getSplitId());
            ps.setString(3, a.getAllocationRole());
            ps.setBigDecimal(4, a.getAllocatedAmount());
            ps.setString(5, a.getAllocationStatus());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new SQLException("Creating settlement allocation failed, no generated allocation_id returned.");
            }
        }
    }

    public List<SettlementAllocation> findBySettlementId(Connection conn, int settlementId) throws SQLException {
        String sql = "SELECT sa.allocation_id, sa.settlement_id, sa.split_id, sa.allocation_role, "
                   + "sa.allocated_amount, sa.allocation_status, sa.created_at, sa.updated_at, "
                   + "e.expense_id, e.description AS expense_description, "
                   + "es.user_id AS debtor_user_id, du.full_name AS debtor_name, "
                   + "e.paid_by AS creditor_user_id, cu.full_name AS creditor_name "
                   + "FROM settlement_allocations sa "
                   + "JOIN expense_splits es ON es.split_id = sa.split_id "
                   + "JOIN expenses e ON e.expense_id = es.expense_id "
                   + "JOIN users du ON du.user_id = es.user_id "
                   + "JOIN users cu ON cu.user_id = e.paid_by "
                   + "WHERE sa.settlement_id = ? "
                   + "ORDER BY sa.allocation_id ASC";
        List<SettlementAllocation> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public void updateStatusBySettlementId(
            Connection conn, int settlementId, String newStatus) throws SQLException {
        String sql = "UPDATE settlement_allocations SET allocation_status = ? WHERE settlement_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, settlementId);
            ps.executeUpdate();
        }
    }

    /**
     * Dynamically computes all active non-self REGULAR expense splits in a household,
     * netting linked non-deleted ADJUSTMENT splits (positive or negative) onto each
     * participant's share, along with verified vs unverified allocation totals.
     */
    public List<SettlementDtos.OpenSplitObligation> findObligationSplits(
            Connection conn, int householdId) throws SQLException {
        String sql =
                "SELECT es.split_id, es.expense_id, e.description, e.expense_date, "
              + "       es.user_id AS debtor_user_id, du.full_name AS debtor_name, "
              + "       e.paid_by AS creditor_user_id, cu.full_name AS creditor_name, "
              + "       es.share_amount AS base_share, "
              + "       COALESCE(adj.adj_share, 0.00) AS adjustment_share, "
              + "       COALESCE(SUM(CASE WHEN sa.allocation_status = 'VERIFIED' THEN sa.allocated_amount ELSE 0 END), 0.00) AS verified_allocated, "
              + "       COALESCE(SUM(CASE WHEN sa.allocation_status IN ('AWAITING_PROOF','PENDING') THEN sa.allocated_amount ELSE 0 END), 0.00) AS unverified_allocated "
              + "FROM expense_splits es "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
              + "JOIN users du ON du.user_id = es.user_id "
              + "JOIN users cu ON cu.user_id = e.paid_by "
              + "LEFT JOIN ( "
              + "    SELECT ae.reference_expense_id, aes.user_id, SUM(aes.share_amount) AS adj_share "
              + "    FROM expenses ae "
              + "    JOIN expense_splits aes ON aes.expense_id = ae.expense_id "
              + "    WHERE ae.household_id = ? "
              + "      AND ae.expense_type = 'ADJUSTMENT' "
              + "      AND ae.is_deleted = FALSE "
              + "      AND ae.reference_expense_id IS NOT NULL "
              + "    GROUP BY ae.reference_expense_id, aes.user_id "
              + ") adj ON adj.reference_expense_id = e.expense_id AND adj.user_id = es.user_id "
              + "LEFT JOIN settlement_allocations sa ON sa.split_id = es.split_id "
              + "WHERE e.household_id = ? "
              + "  AND e.expense_type = 'REGULAR' "
              + "  AND e.is_deleted = FALSE "
              + "  AND es.user_id <> e.paid_by "
              + "GROUP BY es.split_id, es.expense_id, e.description, e.expense_date, "
              + "         es.user_id, du.full_name, e.paid_by, cu.full_name, es.share_amount, adj.adj_share "
              + "ORDER BY e.expense_date ASC, es.split_id ASC";

        List<SettlementDtos.OpenSplitObligation> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BigDecimal base = scale2(rs.getBigDecimal("base_share"));
                    BigDecimal adjShare = scale2(rs.getBigDecimal("adjustment_share"));
                    BigDecimal effectiveShare = base.add(adjShare).setScale(2, RoundingMode.HALF_UP);
                    if (effectiveShare.compareTo(BigDecimal.ZERO) < 0) {
                        effectiveShare = new BigDecimal("0.00");
                    }
                    BigDecimal verified = scale2(rs.getBigDecimal("verified_allocated"));
                    BigDecimal unverified = scale2(rs.getBigDecimal("unverified_allocated"));
                    BigDecimal officialOutstanding = effectiveShare.subtract(verified).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal remainingAvailable = effectiveShare.subtract(verified).subtract(unverified).setScale(2, RoundingMode.HALF_UP);

                    if (officialOutstanding.compareTo(BigDecimal.ZERO) > 0 || remainingAvailable.compareTo(BigDecimal.ZERO) > 0) {
                        SettlementDtos.OpenSplitObligation item = new SettlementDtos.OpenSplitObligation();
                        item.splitId = rs.getInt("split_id");
                        item.expenseId = rs.getInt("expense_id");
                        item.description = rs.getString("description");
                        item.expenseDate = rs.getDate("expense_date").toString();
                        item.debtorUserId = rs.getInt("debtor_user_id");
                        item.debtorName = rs.getString("debtor_name");
                        item.creditorUserId = rs.getInt("creditor_user_id");
                        item.creditorName = rs.getString("creditor_name");
                        item.originalShare = effectiveShare;
                        item.verifiedAllocated = verified;
                        item.unverifiedAllocated = unverified;
                        item.officialOutstanding = officialOutstanding.compareTo(BigDecimal.ZERO) < 0 ? new BigDecimal("0.00") : officialOutstanding;
                        item.remainingAvailableToAllocate = remainingAvailable.compareTo(BigDecimal.ZERO) < 0 ? new BigDecimal("0.00") : remainingAvailable;
                        result.add(item);
                    }
                }
            }
        }
        return result;
    }

    /**
     * Fetches and locks a single expense split with its household, debtor, creditor, and current allocation totals.
     */
    public record LockedSplitInfo(
            int splitId,
            int expenseId,
            int householdId,
            boolean expenseDeleted,
            int debtorUserId,
            int creditorUserId,
            BigDecimal shareAmount,
            BigDecimal verifiedAllocated,
            BigDecimal unverifiedAllocated) {
    }

    public LockedSplitInfo lockSplitAndReadTotals(
            Connection conn, int splitId, int householdId) throws SQLException {
        String lockSql =
                "SELECT es.split_id, es.expense_id, e.household_id, e.is_deleted, "
              + "       es.user_id AS debtor_user_id, e.paid_by AS creditor_user_id, es.share_amount "
              + "FROM expense_splits es "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
              + "WHERE es.split_id = ? AND e.household_id = ? "
              + "FOR UPDATE";

        int expenseId;
        boolean deleted;
        int debtorId;
        int creditorId;
        BigDecimal shareAmount;

        try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
            ps.setInt(1, splitId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                expenseId = rs.getInt("expense_id");
                deleted = rs.getBoolean("is_deleted");
                debtorId = rs.getInt("debtor_user_id");
                creditorId = rs.getInt("creditor_user_id");
                shareAmount = scale2(rs.getBigDecimal("share_amount"));
            }
        }

        String adjSql =
                "SELECT COALESCE(SUM(aes.share_amount), 0.00) AS adj_amt "
              + "FROM expenses ae "
              + "JOIN expense_splits aes ON aes.expense_id = ae.expense_id "
              + "WHERE ae.household_id = ? "
              + "  AND ae.reference_expense_id = ? "
              + "  AND ae.expense_type = 'ADJUSTMENT' "
              + "  AND ae.is_deleted = FALSE "
              + "  AND aes.user_id = ?";
        BigDecimal adjAmt = new BigDecimal("0.00");
        try (PreparedStatement ps = conn.prepareStatement(adjSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, expenseId);
            ps.setInt(3, debtorId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    adjAmt = scale2(rs.getBigDecimal("adj_amt"));
                }
            }
        }
        BigDecimal effectiveShare = shareAmount.add(adjAmt).setScale(2, RoundingMode.HALF_UP);
        if (effectiveShare.compareTo(BigDecimal.ZERO) < 0) {
            effectiveShare = new BigDecimal("0.00");
        }

        String sumSql =
                "SELECT "
              + "  COALESCE(SUM(CASE WHEN allocation_status = 'VERIFIED' THEN allocated_amount ELSE 0 END), 0.00) AS verified_amt, "
              + "  COALESCE(SUM(CASE WHEN allocation_status IN ('AWAITING_PROOF','PENDING') THEN allocated_amount ELSE 0 END), 0.00) AS unverified_amt "
              + "FROM settlement_allocations "
              + "WHERE split_id = ?";
        BigDecimal verified = new BigDecimal("0.00");
        BigDecimal unverified = new BigDecimal("0.00");
        try (PreparedStatement ps = conn.prepareStatement(sumSql)) {
            ps.setInt(1, splitId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    verified = scale2(rs.getBigDecimal("verified_amt"));
                    unverified = scale2(rs.getBigDecimal("unverified_amt"));
                }
            }
        }

        return new LockedSplitInfo(splitId, expenseId, householdId, deleted, debtorId, creditorId, effectiveShare, verified, unverified);
    }

    /**
     * Returns map of splitId -> (verifiedAllocated, unverifiedAllocated) for all splits of an expense.
     */
    public Map<Integer, SettlementDtos.SplitAllocationTotals> findTotalsByExpenseId(
            Connection conn, int expenseId) throws SQLException {
        String sql =
                "SELECT es.split_id, "
              + "  COALESCE(SUM(CASE WHEN sa.allocation_status = 'VERIFIED' THEN sa.allocated_amount ELSE 0 END), 0.00) AS verified_amt, "
              + "  COALESCE(SUM(CASE WHEN sa.allocation_status IN ('AWAITING_PROOF','PENDING') THEN sa.allocated_amount ELSE 0 END), 0.00) AS unverified_amt "
              + "FROM expense_splits es "
              + "LEFT JOIN settlement_allocations sa ON sa.split_id = es.split_id "
              + "WHERE es.expense_id = ? "
              + "GROUP BY es.split_id";
        Map<Integer, SettlementDtos.SplitAllocationTotals> map = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, expenseId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int splitId = rs.getInt("split_id");
                    map.put(splitId, new SettlementDtos.SplitAllocationTotals(
                            splitId,
                            scale2(rs.getBigDecimal("verified_amt")),
                            scale2(rs.getBigDecimal("unverified_amt"))
                    ));
                }
            }
        }
        return map;
    }

    private BigDecimal scale2(BigDecimal v) {
        return v == null ? new BigDecimal("0.00") : v.setScale(2, RoundingMode.HALF_UP);
    }

    private SettlementAllocation mapRow(ResultSet rs) throws SQLException {
        SettlementAllocation a = new SettlementAllocation();
        a.setAllocationId(rs.getLong("allocation_id"));
        a.setSettlementId(rs.getInt("settlement_id"));
        a.setSplitId(rs.getInt("split_id"));
        a.setAllocationRole(rs.getString("allocation_role"));
        a.setAllocatedAmount(rs.getBigDecimal("allocated_amount"));
        a.setAllocationStatus(rs.getString("allocation_status"));
        a.setCreatedAt(rs.getTimestamp("created_at"));
        a.setUpdatedAt(rs.getTimestamp("updated_at"));
        a.setExpenseId(rs.getInt("expense_id"));
        a.setExpenseDescription(rs.getString("expense_description"));
        a.setDebtorUserId(rs.getInt("debtor_user_id"));
        a.setDebtorName(rs.getString("debtor_name"));
        a.setCreditorUserId(rs.getInt("creditor_user_id"));
        a.setCreditorName(rs.getString("creditor_name"));
        return a;
    }
}
