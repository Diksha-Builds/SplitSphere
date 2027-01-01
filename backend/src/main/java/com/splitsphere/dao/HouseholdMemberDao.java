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
                   + "u.full_name, u.email, u.upi_id, h.household_name "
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
                   + "u.full_name, u.email, u.upi_id, h.household_name "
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
                   + "u.full_name, u.email, u.upi_id, h.household_name "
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
    public Optional<HouseholdMember> findLatestByHouseholdAndUser(Connection conn, int householdId, int userId) throws SQLException {
        String sql = "SELECT hm.member_id, hm.household_id, hm.user_id, hm.role, hm.status, hm.joined_at, hm.left_at, "
                   + "u.full_name, u.email, u.upi_id, h.household_name "
                   + "FROM household_members hm "
                   + "JOIN users u ON u.user_id = hm.user_id "
                   + "JOIN households h ON h.household_id = hm.household_id "
                   + "WHERE hm.household_id = ? AND hm.user_id = ? "
                   + "ORDER BY (hm.status = 'ACTIVE') DESC, hm.member_id DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapJoinedRow(rs)) : Optional.empty();
            }
        }
    }

    public record MembershipPeriod(java.sql.Timestamp joinedAt, java.sql.Timestamp leftAt) {
        public boolean contains(java.sql.Timestamp ts) {
            if (ts == null || joinedAt == null || leftAt == null) {
                return false;
            }
            return !ts.before(joinedAt) && !ts.after(leftAt);
        }
    }

    public List<MembershipPeriod> findHistoricalPeriodsByHouseholdAndUser(
            Connection conn, int householdId, int userId) throws SQLException {
        String sql = "SELECT joined_at, left_at FROM household_members "
                   + "WHERE household_id = ? AND user_id = ? AND status IN ('LEFT','REMOVED') AND left_at IS NOT NULL "
                   + "ORDER BY joined_at ASC";
        List<MembershipPeriod> periods = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    periods.add(new MembershipPeriod(rs.getTimestamp("joined_at"), rs.getTimestamp("left_at")));
                }
            }
        }
        return periods;
    }

    public List<HouseholdMember> findPastMembershipsByUser(Connection conn, int userId) throws SQLException {
        String sql = "SELECT hm.member_id, hm.household_id, hm.user_id, hm.role, hm.status, hm.joined_at, hm.left_at, "
                   + "u.full_name, u.email, u.upi_id, h.household_name "
                   + "FROM household_members hm "
                   + "JOIN users u ON u.user_id = hm.user_id "
                   + "JOIN households h ON h.household_id = hm.household_id "
                   + "WHERE hm.user_id = ? AND hm.status IN ('LEFT','REMOVED') "
                   + "ORDER BY hm.left_at DESC, hm.member_id DESC";
        List<HouseholdMember> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapJoinedRow(rs));
                }
            }
        }
        return list;
    }

    public record MemberOutstandingSummary(
            java.math.BigDecimal userOwes,
            java.math.BigDecimal owedToUser,
            java.math.BigDecimal netBalance,
            int pendingSettlementCount,
            int pendingAllocationCount) {
        public boolean hasUnsettledObligations() {
            return pendingSettlementCount > 0
                    || pendingAllocationCount > 0
                    || userOwes.compareTo(java.math.BigDecimal.ZERO) > 0
                    || owedToUser.compareTo(java.math.BigDecimal.ZERO) > 0;
        }
    }

    public MemberOutstandingSummary getOutstandingSummary(Connection conn, int householdId, int userId) throws SQLException {
        java.math.BigDecimal zero = new java.math.BigDecimal("0.00");
        int pendingSettlements = 0;
        int pendingAllocations = 0;
        java.math.BigDecimal userOwes = zero;
        java.math.BigDecimal owedToUser = zero;

        String pendingSettlementSql =
                "SELECT COUNT(*) FROM settlements "
              + "WHERE household_id = ? "
              + "  AND (payer_id = ? OR payee_id = ?) "
              + "  AND status IN ('AWAITING_PROOF', 'PENDING')";
        try (PreparedStatement ps = conn.prepareStatement(pendingSettlementSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    pendingSettlements = rs.getInt(1);
                }
            }
        }

        String pendingAllocationSql =
                "SELECT COUNT(*) FROM settlement_allocations sa "
              + "JOIN expense_splits es ON es.split_id = sa.split_id "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
              + "WHERE e.household_id = ? "
              + "  AND e.is_deleted = FALSE "
              + "  AND (es.user_id = ? OR e.paid_by = ?) "
              + "  AND sa.allocation_status IN ('AWAITING_PROOF', 'PENDING')";
        try (PreparedStatement ps = conn.prepareStatement(pendingAllocationSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    pendingAllocations = rs.getInt(1);
                }
            }
        }

        String owesSql =
                "SELECT COALESCE(SUM(GREATEST(0, (es.share_amount + COALESCE(adj.adj_share, 0.00)) - COALESCE(vp.verified_paid, 0.00))), 0.00) AS total_owes "
              + "FROM expense_splits es "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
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
              + "LEFT JOIN ( "
              + "    SELECT split_id, COALESCE(SUM(allocated_amount), 0.00) AS verified_paid "
              + "    FROM settlement_allocations "
              + "    WHERE allocation_status = 'VERIFIED' "
              + "    GROUP BY split_id "
              + ") vp ON vp.split_id = es.split_id "
              + "WHERE e.household_id = ? "
              + "  AND e.expense_type = 'REGULAR' "
              + "  AND e.is_deleted = FALSE "
              + "  AND es.user_id <> e.paid_by "
              + "  AND es.user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(owesSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, householdId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    java.math.BigDecimal v = rs.getBigDecimal("total_owes");
                    userOwes = v == null ? zero : v.setScale(2, java.math.RoundingMode.HALF_UP);
                }
            }
        }

        String owedSql =
                "SELECT COALESCE(SUM(GREATEST(0, (es.share_amount + COALESCE(adj.adj_share, 0.00)) - COALESCE(vp.verified_paid, 0.00))), 0.00) AS total_owed "
              + "FROM expense_splits es "
              + "JOIN expenses e ON e.expense_id = es.expense_id "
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
              + "LEFT JOIN ( "
              + "    SELECT split_id, COALESCE(SUM(allocated_amount), 0.00) AS verified_paid "
              + "    FROM settlement_allocations "
              + "    WHERE allocation_status = 'VERIFIED' "
              + "    GROUP BY split_id "
              + ") vp ON vp.split_id = es.split_id "
              + "WHERE e.household_id = ? "
              + "  AND e.expense_type = 'REGULAR' "
              + "  AND e.is_deleted = FALSE "
              + "  AND es.user_id <> e.paid_by "
              + "  AND e.paid_by = ?";
        try (PreparedStatement ps = conn.prepareStatement(owedSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, householdId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    java.math.BigDecimal v = rs.getBigDecimal("total_owed");
                    owedToUser = v == null ? zero : v.setScale(2, java.math.RoundingMode.HALF_UP);
                }
            }
        }

        java.math.BigDecimal net = owedToUser.subtract(userOwes).setScale(2, java.math.RoundingMode.HALF_UP);
        return new MemberOutstandingSummary(userOwes, owedToUser, net, pendingSettlements, pendingAllocations);
    }

    public record DeletionHouseholdSummary(
            int householdId,
            String householdName,
            java.math.BigDecimal userOwes,
            java.math.BigDecimal owedToUser,
            int awaitingProofCount,
            int awaitingApprovalCount,
            int pendingAllocationCount) {
        public boolean hasBlockers() {
            return awaitingProofCount > 0
                    || awaitingApprovalCount > 0
                    || pendingAllocationCount > 0
                    || userOwes.compareTo(java.math.BigDecimal.ZERO) > 0
                    || owedToUser.compareTo(java.math.BigDecimal.ZERO) > 0;
        }
    }

    public List<Integer> findAllHouseholdIdsByUser(Connection conn, int userId) throws SQLException {
        String sql = "SELECT DISTINCT household_id FROM ("
                   + "  SELECT household_id FROM household_members WHERE user_id = ? "
                   + "  UNION "
                   + "  SELECT household_id FROM settlements WHERE payer_id = ? OR payee_id = ? "
                   + "  UNION "
                   + "  SELECT e.household_id FROM expense_splits es "
                   + "  JOIN expenses e ON e.expense_id = es.expense_id "
                   + "  WHERE (es.user_id = ? OR e.paid_by = ?) AND e.is_deleted = FALSE"
                   + ") AS hids ORDER BY household_id ASC";
        List<Integer> ids = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            ps.setInt(4, userId);
            ps.setInt(5, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt("household_id"));
                }
            }
        }
        return ids;
    }

    public DeletionHouseholdSummary getDeletionHouseholdSummary(Connection conn, int householdId, int userId)
            throws SQLException {
        MemberOutstandingSummary os = getOutstandingSummary(conn, householdId, userId);
        int awaitingProof = 0;
        int awaitingApproval = 0;
        String householdName = "Household #" + householdId;

        String nameSql = "SELECT household_name FROM households WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(nameSql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    householdName = rs.getString("household_name");
                }
            }
        }

        String countsSql = "SELECT status, COUNT(*) AS cnt FROM settlements "
                         + "WHERE household_id = ? AND (payer_id = ? OR payee_id = ?) "
                         + "  AND status IN ('AWAITING_PROOF', 'PENDING') "
                         + "GROUP BY status";
        try (PreparedStatement ps = conn.prepareStatement(countsSql)) {
            ps.setInt(1, householdId);
            ps.setInt(2, userId);
            ps.setInt(3, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String st = rs.getString("status");
                    int cnt = rs.getInt("cnt");
                    if ("AWAITING_PROOF".equals(st)) {
                        awaitingProof = cnt;
                    } else if ("PENDING".equals(st)) {
                        awaitingApproval = cnt;
                    }
                }
            }
        }

        return new DeletionHouseholdSummary(
                householdId,
                householdName,
                os.userOwes(),
                os.owedToUser(),
                awaitingProof,
                awaitingApproval,
                os.pendingAllocationCount()
        );
    }

    public boolean hasUnsettledDuesOrPendingAllocations(Connection conn, int householdId, int userId) throws SQLException {
        return getOutstandingSummary(conn, householdId, userId).hasUnsettledObligations();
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
        m.setUpiId(rs.getString("upi_id"));
        m.setHouseholdName(rs.getString("household_name"));
        return m;
    }
}
