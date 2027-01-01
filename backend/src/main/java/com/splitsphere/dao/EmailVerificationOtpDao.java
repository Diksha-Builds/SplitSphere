package com.splitsphere.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Optional;

public class EmailVerificationOtpDao {

    public record OtpRecord(
            int otpId,
            int userId,
            String otpHash,
            Timestamp expiresAt,
            int attemptsUsed,
            int maxAttempts,
            Timestamp consumedAt,
            Timestamp createdAt) {
    }

    public int invalidateActiveOtps(Connection conn, int userId) throws SQLException {
        String sql = "UPDATE email_verification_otps SET consumed_at = CURRENT_TIMESTAMP "
                   + "WHERE user_id = ? AND consumed_at IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            return ps.executeUpdate();
        }
    }

    public int insert(Connection conn, int userId, String otpHash, Timestamp expiresAt, int maxAttempts)
            throws SQLException {
        String sql = "INSERT INTO email_verification_otps (user_id, otp_hash, expires_at, attempts_used, max_attempts) "
                   + "VALUES (?, ?, ?, 0, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, userId);
            ps.setString(2, otpHash);
            ps.setTimestamp(3, expiresAt);
            ps.setInt(4, maxAttempts);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating email verification OTP failed, no generated otp_id returned.");
            }
        }
    }

    public Optional<OtpRecord> findLatestActiveForUpdate(Connection conn, int userId) throws SQLException {
        String sql = "SELECT otp_id, user_id, otp_hash, expires_at, attempts_used, max_attempts, consumed_at, created_at "
                   + "FROM email_verification_otps "
                   + "WHERE user_id = ? AND consumed_at IS NULL "
                   + "ORDER BY created_at DESC, otp_id DESC LIMIT 1 FOR UPDATE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new OtpRecord(
                        rs.getInt("otp_id"),
                        rs.getInt("user_id"),
                        rs.getString("otp_hash"),
                        rs.getTimestamp("expires_at"),
                        rs.getInt("attempts_used"),
                        rs.getInt("max_attempts"),
                        rs.getTimestamp("consumed_at"),
                        rs.getTimestamp("created_at")
                ));
            }
        }
    }

    public Optional<Timestamp> findLatestCreatedAt(Connection conn, int userId) throws SQLException {
        String sql = "SELECT created_at FROM email_verification_otps "
                   + "WHERE user_id = ? ORDER BY created_at DESC, otp_id DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getTimestamp("created_at")) : Optional.empty();
            }
        }
    }

    public void incrementAttempts(Connection conn, int otpId) throws SQLException {
        String sql = "UPDATE email_verification_otps SET attempts_used = attempts_used + 1 WHERE otp_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, otpId);
            ps.executeUpdate();
        }
    }

    public void markConsumed(Connection conn, int otpId) throws SQLException {
        String sql = "UPDATE email_verification_otps SET consumed_at = CURRENT_TIMESTAMP WHERE otp_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, otpId);
            ps.executeUpdate();
        }
    }
}
