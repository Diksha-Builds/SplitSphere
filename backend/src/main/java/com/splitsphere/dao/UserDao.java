package com.splitsphere.dao;

import com.splitsphere.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Optional;

public class UserDao {

    public Optional<User> findByEmail(Connection conn, String normalizedEmail) throws SQLException {
        String sql = "SELECT user_id, full_name, email, phone, upi_id, password_hash, is_active, email_verified, created_at, updated_at "
                   + "FROM users WHERE email = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalizedEmail);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<User> findById(Connection conn, int userId) throws SQLException {
        String sql = "SELECT user_id, full_name, email, phone, upi_id, password_hash, is_active, email_verified, created_at, updated_at "
                   + "FROM users WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public boolean existsByEmail(Connection conn, String normalizedEmail) throws SQLException {
        String sql = "SELECT 1 FROM users WHERE email = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalizedEmail);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean existsByEmailExcludingUser(Connection conn, String normalizedEmail, int excludeUserId) throws SQLException {
        String sql = "SELECT 1 FROM users WHERE email = ? AND user_id <> ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, normalizedEmail);
            ps.setInt(2, excludeUserId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public boolean updateProfile(Connection conn, int userId, String fullName, String normalizedEmail, String phone)
            throws SQLException {
        return updateProfile(conn, userId, fullName, normalizedEmail, phone, null);
    }

    public boolean updateProfile(Connection conn, int userId, String fullName, String normalizedEmail, String phone, String upiId)
            throws SQLException {
        String sql = "UPDATE users SET full_name = ?, email = ?, phone = ?, upi_id = ? WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fullName);
            ps.setString(2, normalizedEmail);
            if (phone == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, phone);
            }
            if (upiId == null) {
                ps.setNull(4, Types.VARCHAR);
            } else {
                ps.setString(4, upiId);
            }
            ps.setInt(5, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public Optional<User> findByIdForUpdate(Connection conn, int userId) throws SQLException {
        String sql = "SELECT user_id, full_name, email, phone, upi_id, password_hash, is_active, email_verified, created_at, updated_at "
                   + "FROM users WHERE user_id = ? FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public boolean softDeleteAccount(
            Connection conn,
            int userId,
            String deletedDisplayName,
            String placeholderEmail,
            String unusablePasswordHash) throws SQLException {
        String sql = "UPDATE users SET "
                   + "full_name = ?, "
                   + "email = ?, "
                   + "phone = NULL, "
                   + "upi_id = NULL, "
                   + "password_hash = ?, "
                   + "is_active = FALSE, "
                   + "email_verified = FALSE "
                   + "WHERE user_id = ? AND is_active = TRUE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, deletedDisplayName);
            ps.setString(2, placeholderEmail);
            ps.setString(3, unusablePasswordHash);
            ps.setInt(4, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean markEmailVerified(Connection conn, int userId) throws SQLException {
        String sql = "UPDATE users SET email_verified = TRUE WHERE user_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public int insert(Connection conn, User user) throws SQLException {
        String sql = "INSERT INTO users (full_name, email, phone, password_hash, is_active, email_verified) VALUES (?, ?, ?, ?, TRUE, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail());
            if (user.getPhone() == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, user.getPhone());
            }
            ps.setString(4, user.getPasswordHash());
            ps.setBoolean(5, user.isEmailVerified());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating user failed, no generated user_id returned.");
            }
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {
        User u = new User();
        u.setUserId(rs.getInt("user_id"));
        u.setFullName(rs.getString("full_name"));
        u.setEmail(rs.getString("email"));
        u.setPhone(rs.getString("phone"));
        u.setUpiId(rs.getString("upi_id"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setActive(rs.getBoolean("is_active"));
        u.setEmailVerified(rs.getBoolean("email_verified"));
        u.setCreatedAt(rs.getTimestamp("created_at"));
        u.setUpdatedAt(rs.getTimestamp("updated_at"));
        return u;
    }
}
