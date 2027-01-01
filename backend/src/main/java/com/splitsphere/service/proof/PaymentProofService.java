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
import java.sql.SQLIntegrityConstraintViolationException;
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
        String fileSha256 = FileValidationUtil.sha256Hex(content);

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

            // CRITICAL (Bug 1.6): Before reopening a REJECTED settlement, lock its splits
            // deterministically and verify the remaining open balance has not been paid/claimed
            // by another settlement.
            if (Settlement.STATUS_REJECTED.equals(s.getStatus())) {
                List<com.splitsphere.model.SettlementAllocation> existingAllocs =
                        allocationDao.findBySettlementId(conn, settlementId);
                existingAllocs.sort(java.util.Comparator.comparingInt(com.splitsphere.model.SettlementAllocation::getSplitId));

                Map<Integer, java.math.BigDecimal> reopenTotalsBySplit = new java.util.HashMap<>();
                for (com.splitsphere.model.SettlementAllocation a : existingAllocs) {
                    reopenTotalsBySplit.merge(a.getSplitId(), a.getAllocatedAmount(), java.math.BigDecimal::add);
                }

                for (Map.Entry<Integer, java.math.BigDecimal> entry : reopenTotalsBySplit.entrySet()) {
                    SettlementAllocationDao.LockedSplitInfo locked =
                            allocationDao.lockSplitAndReadTotals(conn, entry.getKey(), s.getHouseholdId());
                    if (locked == null || locked.expenseDeleted()) {
                        throw new ConflictException("allocations", "SPLIT_NO_LONGER_OPEN",
                                "Cannot re-upload proof because a linked expense was deleted.");
                    }
                    java.math.BigDecimal available = locked.shareAmount()
                            .subtract(locked.verifiedAllocated())
                            .subtract(locked.unverifiedAllocated());
                    if (entry.getValue().compareTo(available) > 0) {
                        throw new ConflictException("allocations", "OVER_ALLOCATION",
                                "Cannot reopen this rejected payment because part or all of the debt "
                                        + "has already been paid or claimed by another settlement.");
                    }
                }
            }

            if (proofDao.existsBySha256(conn, fileSha256)) {
                throw new ConflictException("proofFile", "DUPLICATE_PROOF_FILE",
                        "This exact payment proof file has already been uploaded for another payment.");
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
            proof.setFileSha256(fileSha256);
            proof.setReviewStatus(PaymentProof.STATUS_PENDING);

            int proofId;
            try {
                proofId = proofDao.insert(conn, proof);
            } catch (SQLIntegrityConstraintViolationException dupEx) {
                throw new ConflictException("proofFile", "DUPLICATE_PROOF_FILE",
                        "This exact payment proof file has already been uploaded for another payment.");
            }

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
                throw new com.splitsphere.exception.ValidationException("proofFile", "FILE_TOO_LARGE",
                        "Payment proof file exceeds the maximum allowed size of 5 MB.");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
