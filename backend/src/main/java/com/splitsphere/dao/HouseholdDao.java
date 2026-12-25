package com.splitsphere.dao;

import com.splitsphere.model.Household;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Optional;

public class HouseholdDao {

    public int insert(Connection conn, Household household) throws SQLException {
        String sql = "INSERT INTO households (household_name, address, currency_code, created_by, is_active) "
                   + "VALUES (?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, household.getHouseholdName());
            if (household.getAddress() == null) {
                ps.setNull(2, Types.VARCHAR);
            } else {
                ps.setString(2, household.getAddress());
            }
            ps.setString(3, household.getCurrencyCode() == null ? "INR" : household.getCurrencyCode());
            ps.setInt(4, household.getCreatedBy());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating household failed, no generated household_id returned.");
            }
        }
    }

    public Optional<Household> findById(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT household_id, household_name, address, currency_code, created_by, is_active, created_at, updated_at "
                   + "FROM households WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<Household> findByIdForUpdate(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT household_id, household_name, address, currency_code, created_by, is_active, created_at, updated_at "
                   + "FROM households WHERE household_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public void update(Connection conn, int householdId, String householdName, String address) throws SQLException {
        String sql = "UPDATE households SET household_name = ?, address = ? WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, householdName);
            if (address == null) {
                ps.setNull(2, Types.VARCHAR);
            } else {
                ps.setString(2, address);
            }
            ps.setInt(3, householdId);
            ps.executeUpdate();
        }
    }

    public void archive(Connection conn, int householdId) throws SQLException {
        String sql = "UPDATE households SET is_active = FALSE WHERE household_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            ps.executeUpdate();
        }
    }

    public int countActiveMembers(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM household_members WHERE household_id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private Household mapRow(ResultSet rs) throws SQLException {
        Household h = new Household();
        h.setHouseholdId(rs.getInt("household_id"));
        h.setHouseholdName(rs.getString("household_name"));
        h.setAddress(rs.getString("address"));
        h.setCurrencyCode(rs.getString("currency_code"));
        h.setCreatedBy(rs.getInt("created_by"));
        h.setActive(rs.getBoolean("is_active"));
        h.setCreatedAt(rs.getTimestamp("created_at"));
        h.setUpdatedAt(rs.getTimestamp("updated_at"));
        return h;
    }
}
