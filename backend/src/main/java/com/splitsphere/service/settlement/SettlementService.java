package com.splitsphere.service.settlement;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dao.PaymentProofDao;
import com.splitsphere.dao.SettlementAllocationDao;
import com.splitsphere.dao.SettlementAllocationDao.LockedSplitInfo;
import com.splitsphere.dao.SettlementDao;
import com.splitsphere.dto.PaymentProofDtos;
import com.splitsphere.dto.SettlementDtos;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.Notification;
import com.splitsphere.model.PaymentProof;
import com.splitsphere.model.Settlement;
import com.splitsphere.model.SettlementAllocation;
import com.splitsphere.util.JsonUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class SettlementService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final Pattern UTR_PATTERN = Pattern.compile("^\\d{12}$");
    private static final Set<String> PAYMENT_METHODS = Set.of("UPI", "CASH");
    private static final Set<String> SOURCE_TYPES = Set.of("MANUAL");
    private static final Set<String> ALLOCATION_ROLES = Set.of("DIRECT");
    private static final Set<String> SETTLEMENT_STATUSES = Set.of(
            "AWAITING_PROOF", "PENDING", "VERIFIED", "REJECTED", "CANCELLED");

    private final SettlementDao settlementDao = new SettlementDao();
    private final SettlementAllocationDao allocationDao = new SettlementAllocationDao();
    private final PaymentProofDao proofDao = new PaymentProofDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();

    /**
     * Dynamically computes split-level open obligations, pairwise summaries, and member net balances.
     * Never uses a separate balances table; only VERIFIED allocations reduce official outstanding dues.
     */
    public SettlementDtos.ObligationsResponse getObligations(int householdId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            List<SettlementDtos.OpenSplitObligation> openSplits =
                    allocationDao.findObligationSplits(conn, householdId);

            // Compute pairwise summary (from debtor -> to creditor)
            Map<String, SettlementDtos.PairwiseSummary> pairMap = new LinkedHashMap<>();
            // Compute per-member balances
            Map<Integer, SettlementDtos.MemberBalanceSummary> balanceMap = new LinkedHashMap<>();

            // Seed all active members so zero-balance members appear too
            for (HouseholdMember m : memberDao.findByHousehold(conn, householdId)) {
                if (HouseholdMember.STATUS_ACTIVE.equals(m.getStatus())) {
                    SettlementDtos.MemberBalanceSummary mb = new SettlementDtos.MemberBalanceSummary();
                    mb.userId = m.getUserId();
                    mb.fullName = m.getFullName();
                    mb.totalOwedToUser = ZERO;
                    mb.totalUserOwes = ZERO;
                    mb.netBalance = ZERO;
                    balanceMap.put(m.getUserId(), mb);
                }
            }

            for (SettlementDtos.OpenSplitObligation split : openSplits) {
                String pairKey = split.debtorUserId + "->" + split.creditorUserId;
                SettlementDtos.PairwiseSummary ps = pairMap.computeIfAbsent(pairKey, k -> {
                    SettlementDtos.PairwiseSummary s = new SettlementDtos.PairwiseSummary();
                    s.fromUserId = split.debtorUserId;
                    s.fromName = split.debtorName;
                    s.toUserId = split.creditorUserId;
                    s.toName = split.creditorName;
                    s.verifiedOutstanding = ZERO;
                    s.pendingVerification = ZERO;
                    return s;
                });
                ps.verifiedOutstanding = ps.verifiedOutstanding.add(split.officialOutstanding).setScale(2, RoundingMode.HALF_UP);
                ps.pendingVerification = ps.pendingVerification.add(split.unverifiedAllocated).setScale(2, RoundingMode.HALF_UP);

                SettlementDtos.MemberBalanceSummary debtor = balanceMap.computeIfAbsent(split.debtorUserId, id -> {
                    SettlementDtos.MemberBalanceSummary mb = new SettlementDtos.MemberBalanceSummary();
                    mb.userId = id;
                    mb.fullName = split.debtorName;
                    mb.totalOwedToUser = ZERO;
                    mb.totalUserOwes = ZERO;
                    mb.netBalance = ZERO;
                    return mb;
                });
                SettlementDtos.MemberBalanceSummary creditor = balanceMap.computeIfAbsent(split.creditorUserId, id -> {
                    SettlementDtos.MemberBalanceSummary mb = new SettlementDtos.MemberBalanceSummary();
                    mb.userId = id;
                    mb.fullName = split.creditorName;
                    mb.totalOwedToUser = ZERO;
                    mb.totalUserOwes = ZERO;
                    mb.netBalance = ZERO;
                    return mb;
                });

                debtor.totalUserOwes = debtor.totalUserOwes.add(split.officialOutstanding).setScale(2, RoundingMode.HALF_UP);
                creditor.totalOwedToUser = creditor.totalOwedToUser.add(split.officialOutstanding).setScale(2, RoundingMode.HALF_UP);
            }

            List<SettlementDtos.MemberBalanceSummary> memberBalances = new ArrayList<>(balanceMap.values());
            for (SettlementDtos.MemberBalanceSummary mb : memberBalances) {
                mb.netBalance = mb.totalOwedToUser.subtract(mb.totalUserOwes).setScale(2, RoundingMode.HALF_UP);
            }
            memberBalances.sort(Comparator.comparingInt(m -> m.userId));

            // Filter pairwise entries with zero amounts
            List<SettlementDtos.PairwiseSummary> pairwiseList = new ArrayList<>();
            for (SettlementDtos.PairwiseSummary ps : pairMap.values()) {
                if (ps.verifiedOutstanding.compareTo(BigDecimal.ZERO) > 0
                        || ps.pendingVerification.compareTo(BigDecimal.ZERO) > 0) {
                    pairwiseList.add(ps);
                }
            }

            SettlementDtos.ObligationsResponse resp = new SettlementDtos.ObligationsResponse();
            resp.openSplits = openSplits;
            resp.pairwiseSummary = pairwiseList;
            resp.memberBalances = memberBalances;
            return resp;
        }
    }

    public List<SettlementDtos.SettlementResponse> listSettlements(
            int householdId,
            String statusFilter,
            Integer payerId,
            Integer payeeId,
            int page,
            int size) throws SQLException {
        return listSettlements(householdId, statusFilter, payerId, payeeId, null, page, size);
    }

    public List<SettlementDtos.SettlementResponse> listSettlements(
            int householdId,
            String statusFilter,
            Integer payerId,
            Integer payeeId,
            Integer restrictedParticipantUserId,
            List<HouseholdMemberDao.MembershipPeriod> historicalPeriods,
            int page,
            int size) throws SQLException {
        String status = null;
        if (statusFilter != null && !statusFilter.isBlank()) {
            status = statusFilter.trim().toUpperCase(Locale.ROOT);
            if (!SETTLEMENT_STATUSES.contains(status)) {
                throw new ValidationException("status", "INVALID_STATUS", "Invalid settlement status filter.");
            }
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            List<Settlement> rows = settlementDao.findByHouseholdFiltered(
                    conn, householdId, status, payerId, payeeId, restrictedParticipantUserId, historicalPeriods, offset, safeSize);
            List<SettlementDtos.SettlementResponse> result = new ArrayList<>(rows.size());
            for (Settlement s : rows) {
                SettlementDtos.SettlementResponse r = toResponse(s);
                r.allocations = mapAllocations(allocationDao.findBySettlementId(conn, s.getSettlementId()));
                r.latestProofStatus = proofDao.findLatestStatusBySettlementId(conn, s.getSettlementId()).orElse(null);
                result.add(r);
            }
            return result;
        }
    }

    public List<SettlementDtos.SettlementResponse> listSettlements(
            int householdId,
            String statusFilter,
            Integer payerId,
            Integer payeeId,
            java.sql.Timestamp historicalCutoff,
            int page,
            int size) throws SQLException {

        String status = null;
        if (statusFilter != null && !statusFilter.isBlank()) {
            status = statusFilter.trim().toUpperCase(Locale.ROOT);
            if (!SETTLEMENT_STATUSES.contains(status)) {
                throw new ValidationException("status", "INVALID_STATUS", "Invalid settlement status filter.");
            }
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            List<Settlement> rows = settlementDao.findByHouseholdFiltered(
                    conn, householdId, status, payerId, payeeId, historicalCutoff, offset, safeSize);
            List<SettlementDtos.SettlementResponse> result = new ArrayList<>(rows.size());
            for (Settlement s : rows) {
                SettlementDtos.SettlementResponse r = toResponse(s);
                r.allocations = mapAllocations(allocationDao.findBySettlementId(conn, s.getSettlementId()));
                r.latestProofStatus = proofDao.findLatestStatusBySettlementId(conn, s.getSettlementId()).orElse(null);
                result.add(r);
            }
            return result;
        }
    }

    public SettlementDtos.SettlementResponse getSettlementDetail(
            int householdId, int settlementId) throws SQLException {
        return getSettlementDetail(householdId, settlementId, null);
    }

    public SettlementDtos.SettlementResponse getSettlementDetail(
            int householdId,
            int settlementId,
            Integer restrictedParticipantUserId,
            List<HouseholdMemberDao.MembershipPeriod> historicalPeriods) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Settlement s = settlementDao.findByIdAndHousehold(conn, settlementId, householdId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found in this household."));
            if (restrictedParticipantUserId != null
                    && s.getPayerId() != restrictedParticipantUserId
                    && s.getPayeeId() != restrictedParticipantUserId) {
                throw new ForbiddenException("SETTLEMENT_ACCESS_DENIED",
                        "Former members can only view their own payments.");
            }
            if (historicalPeriods != null
                    && !com.splitsphere.dao.ExpenseDao.isTimestampInPeriods(s.getCreatedAt(), historicalPeriods)) {
                throw new ForbiddenException("OUTSIDE_MEMBERSHIP_PERIOD",
                        "Former members cannot view settlements created outside their membership period(s).");
            }
            SettlementDtos.SettlementResponse r = toResponse(s);
            r.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            List<PaymentProof> proofs = proofDao.findBySettlementId(conn, settlementId);
            r.proofs = mapProofs(proofs);
            r.latestProofStatus = proofs.isEmpty() ? null : proofs.get(0).getReviewStatus();
            return r;
        }
    }

    public SettlementDtos.SettlementResponse getSettlementDetail(
            int householdId, int settlementId, java.sql.Timestamp historicalCutoff) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Settlement s = settlementDao.findByIdAndHousehold(conn, settlementId, householdId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found in this household."));
            if (historicalCutoff != null && s.getCreatedAt() != null && s.getCreatedAt().after(historicalCutoff)) {
                throw new ForbiddenException("OUTSIDE_MEMBERSHIP_PERIOD",
                        "Former members cannot view settlements created after their membership ended.");
            }
            SettlementDtos.SettlementResponse r = toResponse(s);
            r.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            List<PaymentProof> proofs = proofDao.findBySettlementId(conn, settlementId);
            r.proofs = mapProofs(proofs);
            r.latestProofStatus = proofs.isEmpty() ? null : proofs.get(0).getReviewStatus();
            return r;
        }
    }

    public SettlementDtos.SettlementResponse createSettlement(
            int householdId,
            int sessionUserId,
            SettlementDtos.CreateSettlementRequest req) throws SQLException {

        validateCreateRequest(sessionUserId, req);

        BigDecimal amount = req.amount.setScale(2, RoundingMode.UNNECESSARY);
        String paymentMethod = (req.paymentMethod == null || req.paymentMethod.isBlank())
                ? Settlement.METHOD_UPI
                : req.paymentMethod.trim().toUpperCase(Locale.ROOT);
        String sourceType = (req.sourceType == null || req.sourceType.isBlank())
                ? Settlement.SOURCE_MANUAL
                : req.sourceType.trim().toUpperCase(Locale.ROOT);
        LocalDate paidDate = parseDate(req.paidDate);
        String transactionRef = validateUtr(paymentMethod, req.transactionRef);
        String payerNotes = trimOrNull(req.payerNotes);
        boolean isCash = Settlement.METHOD_CASH.equals(paymentMethod);
        String initialStatus = isCash ? Settlement.STATUS_PENDING : Settlement.STATUS_AWAITING_PROOF;

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            HouseholdMember payer = memberDao.findActiveByHouseholdAndUser(conn, householdId, sessionUserId)
                    .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                            "You are not an active member of this household."));
            HouseholdMember payee = memberDao.findActiveByHouseholdAndUser(conn, householdId, req.payeeId)
                    .orElseThrow(() -> new NotFoundException("payeeId", "PAYEE_NOT_FOUND",
                            "Payee is not an active member of this household."));

            // Validate allocations and prevent duplicate / invalid / over-allocated rows
            Set<String> seenSplitRoles = new HashSet<>();
            BigDecimal directSum = ZERO;
            BigDecimal debtorOffsetSum = ZERO;
            BigDecimal creditorOffsetSum = ZERO;

            // Sort split IDs to lock deterministically and avoid deadlocks
            List<SettlementDtos.AllocationRequestItem> sortedItems = new ArrayList<>(req.allocations);
            sortedItems.sort(Comparator.comparingInt(i -> i.splitId));

            Map<Integer, LockedSplitInfo> lockedMap = new HashMap<>();
            for (SettlementDtos.AllocationRequestItem item : sortedItems) {
                String role = normalizeRole(item.allocationRole);
                String dupKey = item.splitId + ":" + role;
                if (!seenSplitRoles.add(dupKey)) {
                    throw new ConflictException("allocations", "DUPLICATE_ALLOCATION",
                            "Duplicate allocation for split " + item.splitId + " with role " + role + ".");
                }
                BigDecimal allocAmt = item.allocatedAmount.setScale(2, RoundingMode.UNNECESSARY);

                LockedSplitInfo locked = lockedMap.get(item.splitId);
                if (locked == null) {
                    locked = allocationDao.lockSplitAndReadTotals(conn, item.splitId, householdId);
                    if (locked == null || locked.expenseDeleted()) {
                        throw new NotFoundException("allocations", "SPLIT_NOT_FOUND",
                                "Expense split " + item.splitId + " not found in this household.");
                    }
                    lockedMap.put(item.splitId, locked);
                }

                if (locked.debtorUserId() == locked.creditorUserId()) {
                    throw new ValidationException("allocations", "SELF_PAID_SPLIT",
                            "Cannot allocate settlement against a self-paid split (" + item.splitId + ").");
                }

                if (!SettlementAllocation.ROLE_DIRECT.equals(role)) {
                    throw new ValidationException("allocations", "OFFSET_NOT_SUPPORTED",
                            "Only DIRECT allocations are supported. Offset allocations are disabled.");
                }
                if (locked.debtorUserId() != payer.getUserId() || locked.creditorUserId() != payee.getUserId()) {
                    throw new ValidationException("allocations", "ROLE_MISMATCH",
                            "DIRECT allocation split " + item.splitId
                                    + " must belong to payer as debtor and payee as creditor.");
                }
                directSum = directSum.add(allocAmt);
            }

            // Validate remaining available balance per split (summing across roles if same split appears twice)
            Map<Integer, BigDecimal> totalPerSplit = new HashMap<>();
            for (SettlementDtos.AllocationRequestItem item : req.allocations) {
                BigDecimal allocAmt = item.allocatedAmount.setScale(2, RoundingMode.UNNECESSARY);
                totalPerSplit.merge(item.splitId, allocAmt, BigDecimal::add);
            }
            for (Map.Entry<Integer, BigDecimal> entry : totalPerSplit.entrySet()) {
                LockedSplitInfo locked = lockedMap.get(entry.getKey());
                BigDecimal available = locked.shareAmount()
                        .subtract(locked.verifiedAllocated())
                        .subtract(locked.unverifiedAllocated());
                if (entry.getValue().compareTo(available) > 0) {
                    throw new ConflictException("allocations", "OVER_ALLOCATION",
                            "Allocated amount exceeds remaining open balance for split " + entry.getKey() + ".");
                }
            }

            // Validate sum conservation
            validateAllocationSums(sourceType, amount, directSum, debtorOffsetSum, creditorOffsetSum);

            if (transactionRef != null && settlementDao.existsByTransactionRef(conn, transactionRef)) {
                throw new ConflictException("transactionRef", "DUPLICATE_UTR",
                        "This UTR number has already been used for another payment.");
            }

            Settlement settlement = new Settlement();
            settlement.setHouseholdId(householdId);
            settlement.setPayerId(payer.getUserId());
            settlement.setPayeeId(payee.getUserId());
            settlement.setAmount(amount);
            settlement.setPaymentMethod(paymentMethod);
            settlement.setTransactionRef(transactionRef);
            settlement.setSourceType(sourceType);
            settlement.setStatus(initialStatus);
            settlement.setPayerNotes(payerNotes);
            settlement.setPaidDate(Date.valueOf(paidDate));

            int settlementId = settlementDao.insert(conn, settlement);

            for (SettlementDtos.AllocationRequestItem item : req.allocations) {
                SettlementAllocation alloc = new SettlementAllocation();
                alloc.setSettlementId(settlementId);
                alloc.setSplitId(item.splitId);
                alloc.setAllocationRole(normalizeRole(item.allocationRole));
                alloc.setAllocatedAmount(item.allocatedAmount.setScale(2, RoundingMode.UNNECESSARY));
                alloc.setAllocationStatus(initialStatus);
                allocationDao.insert(conn, alloc);
            }

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    payer.getUserId(),
                    "SETTLEMENT",
                    settlementId,
                    "CREATE",
                    payer.getFullName() + " initiated a " + paymentMethod + " settlement of ₹" + amount.toPlainString()
                            + " to " + payee.getFullName() + " (" + sourceType + ").",
                    null,
                    JsonUtil.toJson(Map.of(
                            "settlementId", settlementId,
                            "payerId", payer.getUserId(),
                            "payeeId", payee.getUserId(),
                            "amount", amount,
                            "paymentMethod", paymentMethod,
                            "status", initialStatus
                    ))
            ));

            if (isCash) {
                Notification n = new Notification(
                        householdId,
                        payee.getUserId(),
                        Notification.TYPE_SETTLEMENT_PENDING,
                        "Cash Payment Recorded",
                        payer.getFullName() + " recorded a cash payment of ₹" + amount.toPlainString()
                                + ". Please verify receipt (no proof required)."
                );
                n.setSettlementId(settlementId);
                notificationDao.insert(conn, n);
            }

            Settlement created = settlementDao.findByIdAndHousehold(conn, settlementId, householdId)
                    .orElseThrow(() -> new IllegalStateException("Created settlement could not be reloaded."));
            SettlementDtos.SettlementResponse resp = toResponse(created);
            resp.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            resp.proofs = List.of();
            resp.latestProofStatus = null;

            conn.commit();
            return resp;
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public SettlementDtos.SettlementResponse cancelSettlement(
            int householdId, int settlementId, int sessionUserId) throws SQLException {
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            Settlement s = settlementDao.findByIdAndHouseholdForUpdate(conn, settlementId, householdId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found in this household."));

            if (s.getPayerId() != sessionUserId) {
                throw new ForbiddenException("PAYER_ONLY", "Only the payer can cancel this settlement.");
            }
            if (!Settlement.STATUS_AWAITING_PROOF.equals(s.getStatus())) {
                throw new ConflictException("status", "INVALID_STATUS_TRANSITION",
                        "Only settlements in AWAITING_PROOF status can be cancelled.");
            }

            settlementDao.updateStatus(conn, settlementId, Settlement.STATUS_CANCELLED);
            allocationDao.updateStatusBySettlementId(conn, settlementId, Settlement.STATUS_CANCELLED);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    sessionUserId,
                    "SETTLEMENT",
                    settlementId,
                    "CANCEL",
                    "Cancelled settlement #" + settlementId + " of ₹" + s.getAmount().toPlainString() + ".",
                    JsonUtil.toJson(Map.of("status", s.getStatus())),
                    JsonUtil.toJson(Map.of("status", Settlement.STATUS_CANCELLED))
            ));

            Settlement updated = settlementDao.findByIdAndHousehold(conn, settlementId, householdId).orElseThrow();
            SettlementDtos.SettlementResponse resp = toResponse(updated);
            resp.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            resp.latestProofStatus = proofDao.findLatestStatusBySettlementId(conn, settlementId).orElse(null);

            conn.commit();
            return resp;
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public SettlementDtos.SettlementResponse verifySettlement(
            int householdId, int settlementId, int sessionUserId, SettlementDtos.ReviewSettlementRequest req)
            throws SQLException {
        String note = req == null ? null : trimOrNull(req.reviewNote);
        if (note != null && note.length() > 300) {
            throw new ValidationException("reviewNote", "INVALID_LENGTH", "reviewNote must not exceed 300 characters.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            Settlement s = settlementDao.findByIdAndHouseholdForUpdate(conn, settlementId, householdId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found in this household."));

            if (s.getPayeeId() != sessionUserId) {
                throw new ForbiddenException("PAYEE_ONLY", "Only the payee can verify this settlement.");
            }
            if (!Settlement.STATUS_PENDING.equals(s.getStatus())) {
                throw new ConflictException("status", "INVALID_STATUS_TRANSITION",
                        "Only PENDING settlements can be verified.");
            }

            settlementDao.updateReview(conn, settlementId, Settlement.STATUS_VERIFIED, sessionUserId, note);
            allocationDao.updateStatusBySettlementId(conn, settlementId, Settlement.STATUS_VERIFIED);
            proofDao.updatePendingProofReview(conn, settlementId, PaymentProof.STATUS_VERIFIED, sessionUserId, note);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    sessionUserId,
                    "SETTLEMENT",
                    settlementId,
                    "VERIFY",
                    s.getPayeeName() + " verified settlement #" + settlementId
                            + " of ₹" + s.getAmount().toPlainString() + " from " + s.getPayerName() + ".",
                    JsonUtil.toJson(Map.of("status", Settlement.STATUS_PENDING)),
                    JsonUtil.toJson(Map.of("status", Settlement.STATUS_VERIFIED))
            ));

            Notification n = new Notification(
                    householdId,
                    s.getPayerId(),
                    Notification.TYPE_SETTLEMENT_VERIFIED,
                    "Settlement Verified",
                    s.getPayeeName() + " verified your payment of ₹" + s.getAmount().toPlainString() + "."
            );
            n.setSettlementId(settlementId);
            notificationDao.insert(conn, n);

            Settlement updated = settlementDao.findByIdAndHousehold(conn, settlementId, householdId).orElseThrow();
            SettlementDtos.SettlementResponse resp = toResponse(updated);
            resp.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            List<PaymentProof> proofs = proofDao.findBySettlementId(conn, settlementId);
            resp.proofs = mapProofs(proofs);
            resp.latestProofStatus = proofs.isEmpty() ? null : proofs.get(0).getReviewStatus();

            conn.commit();
            return resp;
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    public SettlementDtos.SettlementResponse rejectSettlement(
            int householdId, int settlementId, int sessionUserId, SettlementDtos.ReviewSettlementRequest req)
            throws SQLException {
        String note = req == null ? null : trimOrNull(req.reviewNote);
        if (note == null || note.isEmpty()) {
            throw new ValidationException("reviewNote", "REVIEW_NOTE_REQUIRED",
                    "A review note explaining the rejection is required.");
        }
        if (note.length() > 300) {
            throw new ValidationException("reviewNote", "INVALID_LENGTH", "reviewNote must not exceed 300 characters.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            Settlement s = settlementDao.findByIdAndHouseholdForUpdate(conn, settlementId, householdId)
                    .orElseThrow(() -> new NotFoundException("settlementId", "SETTLEMENT_NOT_FOUND",
                            "Settlement not found in this household."));

            if (s.getPayeeId() != sessionUserId) {
                throw new ForbiddenException("PAYEE_ONLY", "Only the payee can reject this settlement.");
            }
            if (!Settlement.STATUS_PENDING.equals(s.getStatus())) {
                throw new ConflictException("status", "INVALID_STATUS_TRANSITION",
                        "Only PENDING settlements can be rejected.");
            }

            settlementDao.updateReview(conn, settlementId, Settlement.STATUS_REJECTED, sessionUserId, note);
            allocationDao.updateStatusBySettlementId(conn, settlementId, Settlement.STATUS_REJECTED);
            proofDao.updatePendingProofReview(conn, settlementId, PaymentProof.STATUS_REJECTED, sessionUserId, note);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    sessionUserId,
                    "SETTLEMENT",
                    settlementId,
                    "REJECT",
                    s.getPayeeName() + " rejected settlement #" + settlementId
                            + " from " + s.getPayerName() + ": " + note,
                    JsonUtil.toJson(Map.of("status", Settlement.STATUS_PENDING)),
                    JsonUtil.toJson(Map.of("status", Settlement.STATUS_REJECTED, "reviewNote", note))
            ));

            Notification n = new Notification(
                    householdId,
                    s.getPayerId(),
                    Notification.TYPE_SETTLEMENT_REJECTED,
                    "Settlement Rejected",
                    s.getPayeeName() + " rejected your payment of ₹" + s.getAmount().toPlainString()
                            + ". Reason: " + note
            );
            n.setSettlementId(settlementId);
            notificationDao.insert(conn, n);

            Settlement updated = settlementDao.findByIdAndHousehold(conn, settlementId, householdId).orElseThrow();
            SettlementDtos.SettlementResponse resp = toResponse(updated);
            resp.allocations = mapAllocations(allocationDao.findBySettlementId(conn, settlementId));
            List<PaymentProof> proofs = proofDao.findBySettlementId(conn, settlementId);
            resp.proofs = mapProofs(proofs);
            resp.latestProofStatus = proofs.isEmpty() ? null : proofs.get(0).getReviewStatus();

            conn.commit();
            return resp;
        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    /**
     * Pure validation helper for allocation sums (also unit-testable).
     */
    public static void validateAllocationSums(
            String sourceType,
            BigDecimal amount,
            BigDecimal directSum,
            BigDecimal debtorOffsetSum,
            BigDecimal creditorOffsetSum) {

        boolean hasDirect = directSum.compareTo(BigDecimal.ZERO) > 0;
        boolean hasDebtor = debtorOffsetSum.compareTo(BigDecimal.ZERO) > 0;
        boolean hasCreditor = creditorOffsetSum.compareTo(BigDecimal.ZERO) > 0;

        if (!Settlement.SOURCE_MANUAL.equals(sourceType)) {
            throw new ValidationException("sourceType", "INVALID_SOURCE_TYPE",
                    "Only MANUAL settlements with DIRECT allocations are supported.");
        }
        if (!hasDirect || hasDebtor || hasCreditor) {
            throw new ValidationException("allocations", "INVALID_ALLOCATION_ROLE",
                    "Only DIRECT allocations are supported. Offset allocations are disabled.");
        }
        if (directSum.compareTo(amount) != 0) {
            throw new ValidationException("allocations", "ALLOCATION_SUM_MISMATCH",
                    "Sum of DIRECT allocations must equal the settlement amount.");
        }
    }

    public static String validateNewPaymentMethod(String rawMethod) {
        String pm = (rawMethod == null || rawMethod.isBlank())
                ? Settlement.METHOD_UPI
                : rawMethod.trim().toUpperCase(Locale.ROOT);
        if (!PAYMENT_METHODS.contains(pm)) {
            throw new ValidationException("paymentMethod", "INVALID_PAYMENT_METHOD",
                    "Only UPI and CASH are supported for new payments.");
        }
        return pm;
    }

    public static String validateUtr(String paymentMethod, String rawRef) {
        String trimmed = rawRef == null ? null : rawRef.trim();
        if (trimmed != null && trimmed.isEmpty()) {
            trimmed = null;
        }
        if (Settlement.METHOD_UPI.equals(paymentMethod)) {
            if (trimmed == null || !UTR_PATTERN.matcher(trimmed).matches()) {
                throw new ValidationException("transactionRef", "INVALID_UTR",
                        "UPI payments require a valid 12-digit UTR number.");
            }
            return trimmed;
        }
        if (trimmed != null && trimmed.length() > 100) {
            throw new ValidationException("transactionRef", "INVALID_LENGTH",
                    "transactionRef must not exceed 100 characters.");
        }
        return trimmed;
    }

    private void validateCreateRequest(int sessionUserId, SettlementDtos.CreateSettlementRequest req) {
        if (req == null) {
            throw new ValidationException("body", "EMPTY_BODY", "Settlement request cannot be empty.");
        }
        if (req.payerId != null && req.payerId != sessionUserId) {
            throw new ForbiddenException("PAYER_ONLY", "You can only create a settlement where you are the payer.");
        }
        if (req.payeeId == null || req.payeeId <= 0) {
            throw new ValidationException("payeeId", "INVALID_PAYEE", "A valid payeeId is required.");
        }
        if (req.payeeId == sessionUserId) {
            throw new ValidationException("payeeId", "SELF_SETTLEMENT", "Payer and payee cannot be the same user.");
        }
        if (req.amount == null
                || req.amount.compareTo(BigDecimal.ZERO) <= 0
                || req.amount.scale() > 2
                || req.amount.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ValidationException("amount", "INVALID_AMOUNT",
                    "Settlement amount must be between ₹0.01 and ₹9,99,99,999.99 with at most 2 decimal places.");
        }
        String pm = validateNewPaymentMethod(req.paymentMethod);
        validateUtr(pm, req.transactionRef);
        if (req.sourceType != null && !req.sourceType.isBlank()) {
            String st = req.sourceType.trim().toUpperCase(Locale.ROOT);
            if (!SOURCE_TYPES.contains(st)) {
                throw new ValidationException("sourceType", "INVALID_SOURCE_TYPE",
                        "Only MANUAL settlements are supported. Optimized settlements are disabled.");
            }
        }
        if (req.paidDate == null || req.paidDate.isBlank()) {
            throw new ValidationException("paidDate", "DATE_REQUIRED", "paidDate is required.");
        }
        parseDate(req.paidDate);
        if (req.payerNotes != null && req.payerNotes.length() > 300) {
            throw new ValidationException("payerNotes", "INVALID_LENGTH",
                    "payerNotes must not exceed 300 characters.");
        }
        if (req.allocations == null || req.allocations.isEmpty()) {
            throw new ValidationException("allocations", "ALLOCATIONS_REQUIRED",
                    "At least one split allocation is required.");
        }
        for (int i = 0; i < req.allocations.size(); i++) {
            SettlementDtos.AllocationRequestItem item = req.allocations.get(i);
            if (item == null || item.splitId == null || item.splitId <= 0) {
                throw new ValidationException("allocations[" + i + "].splitId", "INVALID_SPLIT_ID",
                        "Each allocation requires a valid splitId.");
            }
            if (item.allocatedAmount == null
                    || item.allocatedAmount.compareTo(BigDecimal.ZERO) <= 0
                    || item.allocatedAmount.scale() > 2
                    || item.allocatedAmount.compareTo(new BigDecimal("99999999.99")) > 0) {
                throw new ValidationException("allocations[" + i + "].allocatedAmount", "INVALID_AMOUNT",
                        "Each allocatedAmount must be between ₹0.01 and ₹9,99,99,999.99 with at most 2 decimal places.");
            }
            normalizeRole(item.allocationRole);
        }
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return SettlementAllocation.ROLE_DIRECT;
        }
        String upper = role.trim().toUpperCase(Locale.ROOT);
        if (!ALLOCATION_ROLES.contains(upper)) {
            throw new ValidationException("allocationRole", "OFFSET_NOT_SUPPORTED",
                    "Only DIRECT allocations are supported. Offset allocations are disabled.");
        }
        return upper;
    }

    private LocalDate parseDate(String raw) {
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException("paidDate", "INVALID_DATE", "paidDate must use YYYY-MM-DD format.");
        }
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private SettlementDtos.SettlementResponse toResponse(Settlement s) {
        SettlementDtos.SettlementResponse r = new SettlementDtos.SettlementResponse();
        r.settlementId = s.getSettlementId();
        r.householdId = s.getHouseholdId();
        r.payerId = s.getPayerId();
        r.payerName = s.getPayerName();
        r.payeeId = s.getPayeeId();
        r.payeeName = s.getPayeeName();
        r.amount = s.getAmount().setScale(2, RoundingMode.HALF_UP);
        r.paymentMethod = s.getPaymentMethod();
        r.transactionRef = s.getTransactionRef();
        r.sourceType = s.getSourceType();
        r.status = s.getStatus();
        r.payerNotes = s.getPayerNotes();
        r.paidDate = s.getPaidDate() == null ? null : s.getPaidDate().toString();
        r.reviewedBy = s.getReviewedBy();
        r.reviewedByName = s.getReviewedByName();
        r.reviewNote = s.getReviewNote();
        r.reviewedAt = s.getReviewedAt();
        r.createdAt = s.getCreatedAt();
        r.updatedAt = s.getUpdatedAt();
        return r;
    }

    private List<SettlementDtos.AllocationResponse> mapAllocations(List<SettlementAllocation> rows) {
        List<SettlementDtos.AllocationResponse> list = new ArrayList<>(rows.size());
        for (SettlementAllocation a : rows) {
            SettlementDtos.AllocationResponse r = new SettlementDtos.AllocationResponse();
            r.allocationId = a.getAllocationId();
            r.settlementId = a.getSettlementId();
            r.splitId = a.getSplitId();
            r.expenseId = a.getExpenseId();
            r.expenseDescription = a.getExpenseDescription();
            r.allocationRole = a.getAllocationRole();
            r.allocatedAmount = a.getAllocatedAmount().setScale(2, RoundingMode.HALF_UP);
            r.allocationStatus = a.getAllocationStatus();
            r.debtorUserId = a.getDebtorUserId();
            r.debtorName = a.getDebtorName();
            r.creditorUserId = a.getCreditorUserId();
            r.creditorName = a.getCreditorName();
            list.add(r);
        }
        return list;
    }

    private List<PaymentProofDtos.ProofResponse> mapProofs(List<PaymentProof> rows) {
        List<PaymentProofDtos.ProofResponse> list = new ArrayList<>(rows.size());
        for (PaymentProof p : rows) {
            list.add(toProofResponse(p));
        }
        return list;
    }

    public static PaymentProofDtos.ProofResponse toProofResponse(PaymentProof p) {
        PaymentProofDtos.ProofResponse r = new PaymentProofDtos.ProofResponse();
        r.proofId = p.getProofId();
        r.settlementId = p.getSettlementId();
        r.uploadedBy = p.getUploadedBy();
        r.versionNo = p.getVersionNo();
        r.originalFilename = p.getOriginalFilename();
        r.mimeType = p.getMimeType();
        r.fileSizeBytes = p.getFileSizeBytes();
        r.reviewStatus = p.getReviewStatus();
        r.reviewedBy = p.getReviewedBy();
        r.reviewNote = p.getReviewNote();
        r.reviewedAt = p.getReviewedAt();
        r.uploadedAt = p.getUploadedAt();
        r.fileUrl = "/splitsphere/api/v1/proofs/" + p.getProofId() + "/file";
        return r;
    }
}
