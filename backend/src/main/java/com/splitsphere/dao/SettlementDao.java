package com.splitsphere.dao;

import com.splitsphere.model.Settlement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class SettlementDao {

    public int insert(Connection conn, Settlement s) throws SQLException {
        String sql = "INSERT INTO settlements "
                   + "(household_id, payer_id, payee_id, amount, payment_method, transaction_ref, "
                   + "source_type, status, payer_notes, paid_date) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, s.getHouseholdId());
            ps.setInt(2, s.getPayerId());
            ps.setInt(3, s.getPayeeId());
            ps.setBigDecimal(4, s.getAmount());
            ps.setString(5, s.getPaymentMethod());
            if (s.getTransactionRef() == null) {
                ps.setNull(6, Types.VARCHAR);
            } else {
                ps.setString(6, s.getTransactionRef());
            }
            ps.setString(7, s.getSourceType());
            ps.setString(8, s.getStatus());
            if (s.getPayerNotes() == null) {
                ps.setNull(9, Types.VARCHAR);
            } else {
                ps.setString(9, s.getPayerNotes());
            }
            ps.setDate(10, s.getPaidDate());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating settlement failed, no generated settlement_id returned.");
            }
        }
    }

    public boolean existsByTransactionRef(Connection conn, String transactionRef) throws SQLException {
        if (transactionRef == null || transactionRef.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM settlements WHERE transaction_ref = ? AND status <> 'CANCELLED' LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, transactionRef);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public Optional<Settlement> findById(Connection conn, int settlementId) throws SQLException {
        String sql = baseSelect() + "WHERE s.settlement_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Settlement> findByIdAndHousehold(
            Connection conn, int settlementId, int householdId) throws SQLException {
        String sql = baseSelect() + "WHERE s.settlement_id = ? AND s.household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Settlement> findByIdForUpdate(Connection conn, int settlementId) throws SQLException {
        String sql = baseSelect() + "WHERE s.settlement_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Settlement> findByIdAndHouseholdForUpdate(
            Connection conn, int settlementId, int householdId) throws SQLException {
        String sql = baseSelect() + "WHERE s.settlement_id = ? AND s.household_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public List<Settlement> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String status,
            Integer payerId,
            Integer payeeId,
            int offset,
            int limit) throws SQLException {
        return findByHouseholdFiltered(conn, householdId, status, payerId, payeeId, null, offset, limit);
    }

    public List<Settlement> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String status,
            Integer payerId,
            Integer payeeId,
            Integer restrictedParticipantUserId,
            List<HouseholdMemberDao.MembershipPeriod> periods,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(baseSelect()).append("WHERE s.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);

        ExpenseDao.appendPeriodWindow(sql, params, "s.created_at", periods);
        if (restrictedParticipantUserId != null) {
            sql.append("AND (s.payer_id = ? OR s.payee_id = ?) ");
            params.add(restrictedParticipantUserId);
            params.add(restrictedParticipantUserId);
        }
        if (status != null) {
            sql.append("AND s.status = ? ");
            params.add(status);
        }
        if (payerId != null) {
            sql.append("AND s.payer_id = ? ");
            params.add(payerId);
        }
        if (payeeId != null) {
            sql.append("AND s.payee_id = ? ");
            params.add(payeeId);
        }
        sql.append("ORDER BY s.created_at DESC, s.settlement_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Settlement> list = new ArrayList<>();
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

    public List<Settlement> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String status,
            Integer payerId,
            Integer payeeId,
            java.sql.Timestamp createdBefore,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(baseSelect()).append("WHERE s.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);

        if (createdBefore != null) {
            sql.append("AND s.created_at <= ? ");
            params.add(createdBefore);
        }
        if (status != null) {
            sql.append("AND s.status = ? ");
            params.add(status);
        }
        if (payerId != null) {
            sql.append("AND s.payer_id = ? ");
            params.add(payerId);
        }
        if (payeeId != null) {
            sql.append("AND s.payee_id = ? ");
            params.add(payeeId);
        }
        sql.append("ORDER BY s.created_at DESC, s.settlement_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Settlement> list = new ArrayList<>();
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

    public boolean updateStatus(Connection conn, int settlementId, String newStatus) throws SQLException {
        String sql = "UPDATE settlements SET status = ? WHERE settlement_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, settlementId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean updateReview(
            Connection conn,
            int settlementId,
            String newStatus,
            int reviewedBy,
            String reviewNote) throws SQLException {
        String sql = "UPDATE settlements SET status = ?, reviewed_by = ?, review_note = ?, "
                   + "reviewed_at = CURRENT_TIMESTAMP WHERE settlement_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, reviewedBy);
            if (reviewNote == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, reviewNote);
            }
            ps.setInt(4, settlementId);
            return ps.executeUpdate() > 0;
        }
    }

    private String baseSelect() {
        return "SELECT s.settlement_id, s.household_id, s.payer_id, s.payee_id, s.amount, "
             + "s.payment_method, s.transaction_ref, s.source_type, s.status, s.payer_notes, "
             + "s.paid_date, s.reviewed_by, s.review_note, s.reviewed_at, s.created_at, s.updated_at, "
             + "payer.full_name AS payer_name, payee.full_name AS payee_name, "
             + "rev.full_name AS reviewed_by_name "
             + "FROM settlements s "
             + "JOIN users payer ON payer.user_id = s.payer_id "
             + "JOIN users payee ON payee.user_id = s.payee_id "
             + "LEFT JOIN users rev ON rev.user_id = s.reviewed_by ";
    }

    private Settlement mapRow(ResultSet rs) throws SQLException {
        Settlement s = new Settlement();
        s.setSettlementId(rs.getInt("settlement_id"));
        s.setHouseholdId(rs.getInt("household_id"));
        s.setPayerId(rs.getInt("payer_id"));
        s.setPayeeId(rs.getInt("payee_id"));
        s.setAmount(rs.getBigDecimal("amount"));
        s.setPaymentMethod(rs.getString("payment_method"));
        s.setTransactionRef(rs.getString("transaction_ref"));
        s.setSourceType(rs.getString("source_type"));
        s.setStatus(rs.getString("status"));
        s.setPayerNotes(rs.getString("payer_notes"));
        s.setPaidDate(rs.getDate("paid_date"));
        int reviewedBy = rs.getInt("reviewed_by");
        s.setReviewedBy(rs.wasNull() ? null : reviewedBy);
        s.setReviewNote(rs.getString("review_note"));
        s.setReviewedAt(rs.getTimestamp("reviewed_at"));
        s.setCreatedAt(rs.getTimestamp("created_at"));
        s.setUpdatedAt(rs.getTimestamp("updated_at"));
        s.setPayerName(rs.getString("payer_name"));
        s.setPayeeName(rs.getString("payee_name"));
        s.setReviewedByName(rs.getString("reviewed_by_name"));
        return s;
    }
}
