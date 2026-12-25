package com.splitsphere.service.proof;

import com.splitsphere.config.AppConfig;
import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dao.PaymentProofDao;
import com.splitsphere.dao.SettlementAllocationDao;
import com.splitsphere.dao.SettlementDao;
import com.splitsphere.dto.PaymentProofDtos;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.Notification;
import com.splitsphere.model.PaymentProof;
import com.splitsphere.model.Settlement;
import com.splitsphere.service.settlement.SettlementService;
import com.splitsphere.util.JsonUtil;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PaymentProofService {

    private final SettlementDao settlementDao = new SettlementDao();
    private final SettlementAllocationDao allocationDao = new SettlementAllocationDao();
    private final PaymentProofDao proofDao = new PaymentProofDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();

    public record AuthorizedProofFile(PaymentProof proof, Path filePath) {
    }

    public PaymentProofDtos.ProofResponse uploadProof(
            int settlementId,
            int sessionUserId,
            String originalFilename,
            String declaredMimeType,
            long declaredSize,
            InputStream fileStream) throws SQLException, IOException {

        long maxBytes = Math.min(AppConfig.getProofMaxFileSizeBytes(), FileValidationUtil.HARD_MAX_BYTES);
        if (declaredSize > maxBytes) {
            // Re-run through validator for consistent error payload
            FileValidationUtil.validate(originalFilename, declaredMimeType, new byte[0], declaredSize, maxBytes);
        }

        byte[] content = readBounded(fileStream, maxBytes);
        FileValidationUtil.ValidatedProofFile validated =
                FileValidationUtil.validate(originalFilename, declaredMimeType, content, content.length, maxBytes);

        Path savedFile = null;
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            Settlement s = settlementDao.findByIdForUpdate(conn, settlementId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found."));

            if (s.getPayerId() != sessionUserId) {
                throw new ForbiddenException("PAYER_ONLY",
                        "Only the payer of this settlement can upload payment proof.");
            }
            if (!Settlement.STATUS_AWAITING_PROOF.equals(s.getStatus())
                    && !Settlement.STATUS_REJECTED.equals(s.getStatus())) {
                throw new ConflictException("status", "INVALID_STATUS_FOR_UPLOAD",
                        "Payment proof can only be uploaded when settlement status is AWAITING_PROOF or REJECTED.");
            }

            int versionNo = proofDao.getNextVersionNo(conn, settlementId);
            String relativePath = "household-" + s.getHouseholdId()
                    + "/settlement-" + settlementId
                    + "/" + validated.storedFilename();

            Path storageRoot = Paths.get(AppConfig.getProofStorageDir()).toAbsolutePath().normalize();
            savedFile = FileValidationUtil.resolveSafePath(storageRoot, relativePath);
            Files.createDirectories(savedFile.getParent());
            Files.write(savedFile, content);

            PaymentProof proof = new PaymentProof();
            proof.setSettlementId(settlementId);
            proof.setUploadedBy(sessionUserId);
            proof.setVersionNo(versionNo);
            proof.setOriginalFilename(validated.sanitizedOriginalName());
            proof.setStoredFilename(validated.storedFilename());
            proof.setRelativePath(relativePath);
            proof.setMimeType(validated.verifiedMimeType());
            proof.setFileSizeBytes(content.length);
            proof.setReviewStatus(PaymentProof.STATUS_PENDING);

            int proofId = proofDao.insert(conn, proof);

            settlementDao.updateStatus(conn, settlementId, Settlement.STATUS_PENDING);
            allocationDao.updateStatusBySettlementId(conn, settlementId, Settlement.STATUS_PENDING);

            activityLogDao.insert(conn, new ActivityLog(
                    s.getHouseholdId(),
                    sessionUserId,
                    "PAYMENT_PROOF",
                    proofId,
                    "UPLOAD",
                    s.getPayerName() + " uploaded payment proof v" + versionNo
                            + " for settlement #" + settlementId + ".",
                    null,
                    JsonUtil.toJson(Map.of(
                            "proofId", proofId,
                            "settlementId", settlementId,
                            "versionNo", versionNo,
                            "mimeType", validated.verifiedMimeType(),
                            "fileSizeBytes", content.length
                    ))
            ));

            Notification n = new Notification(
                    s.getHouseholdId(),
                    s.getPayeeId(),
                    Notification.TYPE_SETTLEMENT_PENDING,
                    "Payment Proof Uploaded",
                    s.getPayerName() + " uploaded payment proof (v" + versionNo + ") for ₹"
                            + s.getAmount().toPlainString() + ". Please review and verify."
            );
            n.setSettlementId(settlementId);
            notificationDao.insert(conn, n);

            PaymentProof inserted = proofDao.findById(conn, proofId)
                    .orElseThrow(() -> new IllegalStateException("Uploaded proof could not be reloaded."));

            conn.commit();
            return SettlementService.toProofResponse(inserted);
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            if (savedFile != null) {
                try {
                    Files.deleteIfExists(savedFile);
                } catch (IOException ignored) {
                    // Best-effort cleanup of orphan file
                }
            }
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public List<PaymentProofDtos.ProofResponse> listProofs(int settlementId, int sessionUserId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Settlement s = settlementDao.findById(conn, settlementId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found."));

            if (s.getPayerId() != sessionUserId && s.getPayeeId() != sessionUserId) {
                throw new ForbiddenException("PROOF_ACCESS_DENIED",
                        "Only the payer and payee of this settlement can view its payment proofs.");
            }

            List<PaymentProof> rows = proofDao.findBySettlementId(conn, settlementId);
            List<PaymentProofDtos.ProofResponse> result = new ArrayList<>(rows.size());
            for (PaymentProof p : rows) {
                result.add(SettlementService.toProofResponse(p));
            }
            return result;
        }
    }

    public AuthorizedProofFile getAuthorizedProofFile(int proofId, int sessionUserId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            PaymentProof proof = proofDao.findById(conn, proofId)
                    .orElseThrow(() -> new NotFoundException("proofId", "PROOF_NOT_FOUND",
                            "Payment proof not found."));

            Settlement s = settlementDao.findById(conn, proof.getSettlementId())
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Associated settlement not found."));

            if (s.getPayerId() != sessionUserId && s.getPayeeId() != sessionUserId) {
                throw new ForbiddenException("PROOF_ACCESS_DENIED",
                        "Only the payer and payee of this settlement can download this payment proof.");
            }

            Path storageRoot = Paths.get(AppConfig.getProofStorageDir()).toAbsolutePath().normalize();
            Path resolved = FileValidationUtil.resolveSafePath(storageRoot, proof.getRelativePath());
            if (!Files.exists(resolved) || !Files.isReadable(resolved)) {
                throw new NotFoundException("proofId", "PROOF_FILE_MISSING",
                        "Payment proof file is not available on storage.");
            }
            return new AuthorizedProofFile(proof, resolved);
        }
    }

    private byte[] readBounded(InputStream in, long maxBytes) throws IOException {
        if (in == null) {
            return new byte[0];
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                // Stop reading immediately to prevent memory exhaustion
                FileValidationUtil.validate("upload.pdf", "application/pdf", new byte[0], total, maxBytes);
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
