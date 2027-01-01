package com.splitsphere.dao;

import com.splitsphere.model.PaymentProof;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PaymentProofDao {

    public int getNextVersionNo(Connection conn, int settlementId) throws SQLException {
        String sql = "SELECT COALESCE(MAX(version_no), 0) + 1 FROM payment_proofs WHERE settlement_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 1;
            }
        }
    }

    public boolean existsBySha256(Connection conn, String fileSha256) throws SQLException {
        if (fileSha256 == null || fileSha256.isBlank()) {
            return false;
        }
        String sql = "SELECT 1 FROM payment_proofs WHERE file_sha256 = ? LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, fileSha256);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public int insert(Connection conn, PaymentProof p) throws SQLException {
        String sql = "INSERT INTO payment_proofs "
                   + "(settlement_id, uploaded_by, version_no, original_filename, stored_filename, "
                   + "relative_path, mime_type, file_size_bytes, file_sha256, review_status) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, p.getSettlementId());
            ps.setInt(2, p.getUploadedBy());
            ps.setInt(3, p.getVersionNo());
            ps.setString(4, p.getOriginalFilename());
            ps.setString(5, p.getStoredFilename());
            ps.setString(6, p.getRelativePath());
            ps.setString(7, p.getMimeType());
            ps.setLong(8, p.getFileSizeBytes());
            if (p.getFileSha256() == null) {
                ps.setNull(9, Types.CHAR);
            } else {
                ps.setString(9, p.getFileSha256());
            }
            ps.setString(10, p.getReviewStatus());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating payment proof failed, no generated proof_id returned.");
            }
        }
    }

    public List<PaymentProof> findBySettlementId(Connection conn, int settlementId) throws SQLException {
        String sql = "SELECT proof_id, settlement_id, uploaded_by, version_no, original_filename, "
                   + "stored_filename, relative_path, mime_type, file_size_bytes, file_sha256, review_status, "
                   + "reviewed_by, review_note, reviewed_at, uploaded_at "
                   + "FROM payment_proofs "
                   + "WHERE settlement_id = ? "
                   + "ORDER BY version_no DESC";
        List<PaymentProof> list = new ArrayList<>();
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

    public Optional<PaymentProof> findById(Connection conn, int proofId) throws SQLException {
        String sql = "SELECT proof_id, settlement_id, uploaded_by, version_no, original_filename, "
                   + "stored_filename, relative_path, mime_type, file_size_bytes, file_sha256, review_status, "
                   + "reviewed_by, review_note, reviewed_at, uploaded_at "
                   + "FROM payment_proofs WHERE proof_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, proofId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    public Optional<String> findLatestStatusBySettlementId(Connection conn, int settlementId) throws SQLException {
        String sql = "SELECT review_status FROM payment_proofs "
                   + "WHERE settlement_id = ? ORDER BY version_no DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, settlementId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString("review_status")) : Optional.empty();
            }
        }
    }

    public void updatePendingProofReview(
            Connection conn, int settlementId, String reviewStatus, int reviewedBy, String reviewNote) throws SQLException {
        String sql = "UPDATE payment_proofs "
                   + "SET review_status = ?, reviewed_by = ?, review_note = ?, reviewed_at = CURRENT_TIMESTAMP "
                   + "WHERE settlement_id = ? AND review_status = 'PENDING'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, reviewStatus);
            ps.setInt(2, reviewedBy);
            if (reviewNote == null) {
                ps.setNull(3, Types.VARCHAR);
            } else {
                ps.setString(3, reviewNote);
            }
            ps.setInt(4, settlementId);
            ps.executeUpdate();
        }
    }

    private PaymentProof mapRow(ResultSet rs) throws SQLException {
        PaymentProof p = new PaymentProof();
        p.setProofId(rs.getInt("proof_id"));
        p.setSettlementId(rs.getInt("settlement_id"));
        p.setUploadedBy(rs.getInt("uploaded_by"));
        p.setVersionNo(rs.getInt("version_no"));
        p.setOriginalFilename(rs.getString("original_filename"));
        p.setStoredFilename(rs.getString("stored_filename"));
        p.setRelativePath(rs.getString("relative_path"));
        p.setMimeType(rs.getString("mime_type"));
        p.setFileSizeBytes(rs.getLong("file_size_bytes"));
        p.setFileSha256(rs.getString("file_sha256"));
        p.setReviewStatus(rs.getString("review_status"));
        int reviewedBy = rs.getInt("reviewed_by");
        p.setReviewedBy(rs.wasNull() ? null : reviewedBy);
        p.setReviewNote(rs.getString("review_note"));
        p.setReviewedAt(rs.getTimestamp("reviewed_at"));
        p.setUploadedAt(rs.getTimestamp("uploaded_at"));
        return p;
    }
}
