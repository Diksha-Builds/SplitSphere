package com.splitsphere.dao;

import com.splitsphere.model.HouseholdInvitation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class HouseholdInvitationDao {

    public int insert(Connection conn, HouseholdInvitation inv) throws SQLException {
        String sql = "INSERT INTO household_invitations "
                   + "(household_id, invite_code, created_by, is_active, max_uses, used_count, expires_at) "
                   + "VALUES (?, ?, ?, TRUE, ?, 0, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, inv.getHouseholdId());
            ps.setString(2, inv.getInviteCode());
            ps.setInt(3, inv.getCreatedBy());
            if (inv.getMaxUses() == null) {
                ps.setNull(4, Types.INTEGER);
            } else {
                ps.setInt(4, inv.getMaxUses());
            }
            if (inv.getExpiresAt() == null) {
                ps.setNull(5, Types.TIMESTAMP);
            } else {
                ps.setTimestamp(5, inv.getExpiresAt());
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating invitation failed, no generated invitation_id returned.");
            }
        }
    }

    public boolean existsByCode(Connection conn, String inviteCode) throws SQLException {
        String sql = "SELECT 1 FROM household_invitations WHERE invite_code = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, inviteCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public Optional<HouseholdInvitation> findByCodeForUpdate(Connection conn, String inviteCode) throws SQLException {
        String sql = "SELECT invitation_id, household_id, invite_code, created_by, is_active, max_uses, used_count, expires_at, created_at "
                   + "FROM household_invitations WHERE invite_code = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, inviteCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<HouseholdInvitation> findByIdAndHousehold(Connection conn, int invitationId, int householdId) throws SQLException {
        String sql = "SELECT invitation_id, household_id, invite_code, created_by, is_active, max_uses, used_count, expires_at, created_at "
                   + "FROM household_invitations WHERE invitation_id = ? AND household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, invitationId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public List<HouseholdInvitation> findByHousehold(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT invitation_id, household_id, invite_code, created_by, is_active, max_uses, used_count, expires_at, created_at "
                   + "FROM household_invitations WHERE household_id = ? ORDER BY created_at DESC";
        List<HouseholdInvitation> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public void incrementUsedCount(Connection conn, int invitationId) throws SQLException {
        String sql = "UPDATE household_invitations SET used_count = used_count + 1 WHERE invitation_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, invitationId);
            ps.executeUpdate();
        }
    }

    public void revoke(Connection conn, int invitationId, int householdId) throws SQLException {
        String sql = "UPDATE household_invitations SET is_active = FALSE WHERE invitation_id = ? AND household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, invitationId);
            ps.setInt(2, householdId);
            ps.executeUpdate();
        }
    }

    public int revokeAllActiveByHousehold(Connection conn, int householdId) throws SQLException {
        String sql = "UPDATE household_invitations SET is_active = FALSE WHERE household_id = ? AND is_active = TRUE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            return ps.executeUpdate();
        }
    }

    private HouseholdInvitation mapRow(ResultSet rs) throws SQLException {
        HouseholdInvitation inv = new HouseholdInvitation();
        inv.setInvitationId(rs.getInt("invitation_id"));
        inv.setHouseholdId(rs.getInt("household_id"));
        inv.setInviteCode(rs.getString("invite_code"));
        inv.setCreatedBy(rs.getInt("created_by"));
        inv.setActive(rs.getBoolean("is_active"));
        int maxUses = rs.getInt("max_uses");
        inv.setMaxUses(rs.wasNull() ? null : maxUses);
        inv.setUsedCount(rs.getInt("used_count"));
        inv.setExpiresAt(rs.getTimestamp("expires_at"));
        inv.setCreatedAt(rs.getTimestamp("created_at"));
        return inv;
    }
}
