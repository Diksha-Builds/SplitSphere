package com.splitsphere.dao;

import com.splitsphere.model.HouseholdMember;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class HouseholdMemberDao {

    public Optional<HouseholdMember> findActiveByUserId(Connection conn, int userId) throws SQLException {
        String sql = "SELECT hm.member_id, hm.household_id, hm.user_id, hm.role, hm.status, hm.joined_at, hm.left_at, "
                   + "u.full_name, u.email, h.household_name "
                   + "FROM household_members hm "
                   + "JOIN users u ON u.user_id = hm.user_id "
                   + "JOIN households h ON h.household_id = hm.household_id "
                   + "WHERE hm.user_id = ? AND hm.status = 'ACTIVE' AND h.is_active = TRUE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapJoinedRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<HouseholdMember> findActiveByHouseholdAndUser(Connection conn, int householdId, int userId) throws SQLException {
        String sql = "SELECT hm.member_id, hm.household_id, hm.user_id, hm.role, hm.status, hm.joined_at, hm.left_at, "
                   + "u.full_name, u.email, h.household_name "
                   + "FROM household_members hm "
                   + "JOIN users u ON u.user_id = hm.user_id "
                   + "JOIN households h ON h.household_id = hm.household_id "
                   + "WHERE hm.household_id = ? AND hm.user_id = ? AND hm.status = 'ACTIVE' AND h.is_active = TRUE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapJoinedRow(rs)) : Optional.empty();
            }
        }
    }

    public List<HouseholdMember> findByHousehold(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT hm.member_id, hm.household_id, hm.user_id, hm.role, hm.status, hm.joined_at, hm.left_at, "
                   + "u.full_name, u.email, h.household_name "
                   + "FROM household_members hm "
                   + "JOIN users u ON u.user_id = hm.user_id "
                   + "JOIN households h ON h.household_id = hm.household_id "
                   + "WHERE hm.household_id = ? "
                   + "ORDER BY (hm.status = 'ACTIVE') DESC, (hm.role = 'ADMIN') DESC, hm.joined_at ASC";
        List<HouseholdMember> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapJoinedRow(rs));
                }
            }
        }
        return list;
    }

    public List<Integer> findActiveUserIds(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT user_id FROM household_members WHERE household_id = ? AND status = 'ACTIVE'";
        List<Integer> ids = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt("user_id"));
                }
            }
        }
        return ids;
    }

    public int insert(Connection conn, int householdId, int userId, String role) throws SQLException {
        String sql = "INSERT INTO household_members (household_id, user_id, role, status) VALUES (?, ?, ?, 'ACTIVE')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setString(3, role);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating household member failed, no generated member_id returned.");
            }
        }
    }

    public void updateRole(Connection conn, int memberId, String newRole) throws SQLException {
        String sql = "UPDATE household_members SET role = ? WHERE member_id = ? AND status = 'ACTIVE'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newRole);
            ps.setInt(2, memberId);

            int affectedRows = ps.executeUpdate();

            if (affectedRows != 1) {
                throw new SQLException("Failed to update household member role.");
            }
        }
    }

    public void markInactive(Connection conn, int memberId, String newStatus) throws SQLException {
        String sql = "UPDATE household_members SET status = ?, left_at = CURRENT_TIMESTAMP WHERE member_id = ? AND status = 'ACTIVE'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, memberId);

            int affectedRows = ps.executeUpdate();

            if (affectedRows != 1) {
                throw new SQLException("Failed to update household member status.");
            }
        }
    }

    /**
     * Read-only Phase 1 guard checking existing expenses, expense_splits,
     * settlements, and settlement_allocations directly (no M4 endpoints or balances table).
     * Blocks leaving/removal if any unsettled verified-split obligation or unverified
     * settlement/allocation exists for the user in this household.
     */
    public boolean hasUnsettledDuesOrPendingAllocations(Connection conn, int householdId, int userId) throws SQLException {
        // 1. Any pending / awaiting-proof settlement involving this user in this household
        String pendingSettlementSql =
                "SELECT 1 FROM settlements "
              + "WHERE household_id = ? "
              + "  AND (payer_id = ? OR payee_id = ?) "
              + "  AND status IN ('AWAITING_PROOF', 'PENDING') "
              + "LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(pendingSettlementSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return true;
                }
            }
        }

        // 2. Any unverified allocation directly referencing a split involving this user
        String pendingAllocationSql =
                "SELECT 1 FROM settlement_allocations sa "
              + "JOIN expense_splits es ON es.split_id = sa.split_id "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
              + "WHERE e.household_id = ? "
              + "  AND e.is_deleted = FALSE "
              + "  AND (es.user_id = ? OR e.paid_by = ?) "
              + "  AND sa.allocation_status IN ('AWAITING_PROOF', 'PENDING') "
              + "LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(pendingAllocationSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return true;
                }
            }
        }

        // 3. Any active non-self expense split involving this user with non-zero remaining verified balance
        String unsettledSplitSql =
                "SELECT 1 "
              + "FROM expense_splits es "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
              + "LEFT JOIN ( "
              + "    SELECT split_id, COALESCE(SUM(allocated_amount), 0.00) AS verified_paid "
              + "    FROM settlement_allocations "
              + "    WHERE allocation_status = 'VERIFIED' "
              + "    GROUP BY split_id "
              + ") vp ON vp.split_id = es.split_id "
              + "WHERE e.household_id = ? "
              + "  AND e.is_deleted = FALSE "
              + "  AND es.user_id <> e.paid_by "
              + "  AND (es.user_id = ? OR e.paid_by = ?) "
              + "  AND (es.share_amount - COALESCE(vp.verified_paid, 0.00)) <> 0 "
              + "LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(unsettledSplitSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private HouseholdMember mapJoinedRow(ResultSet rs) throws SQLException {
        HouseholdMember m = new HouseholdMember();
        m.setMemberId(rs.getInt("member_id"));
        m.setHouseholdId(rs.getInt("household_id"));
        m.setUserId(rs.getInt("user_id"));
        m.setRole(rs.getString("role"));
        m.setStatus(rs.getString("status"));
        m.setJoinedAt(rs.getTimestamp("joined_at"));
        m.setLeftAt(rs.getTimestamp("left_at"));
        m.setFullName(rs.getString("full_name"));
        m.setEmail(rs.getString("email"));
        m.setHouseholdName(rs.getString("household_name"));
        return m;
    }
}
