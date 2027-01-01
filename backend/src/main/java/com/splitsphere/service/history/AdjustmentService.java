package com.splitsphere.service.history;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.ExpenseDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dao.SettlementAllocationDao;
import com.splitsphere.dto.BudgetDtos;
import com.splitsphere.dto.ExpenseDtos;
import com.splitsphere.dto.FairnessDtos;
import com.splitsphere.dto.HistoryDtos;
import com.splitsphere.dto.SettlementDtos;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.Expense;
import com.splitsphere.model.ExpenseSplit;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.Notification;
import com.splitsphere.service.budget.BudgetService;
import com.splitsphere.util.JsonUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M9 Expense Adjustment and enriched Expense Detail service.
 * Preserves original expense records verbatim and attributes adjustments to the original expense month.
 */
public class AdjustmentService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final ExpenseDao expenseDao = new ExpenseDao();
    private final SettlementAllocationDao allocationDao = new SettlementAllocationDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();
    private final BudgetService budgetService = new BudgetService();

    /**
     * Pure validation helper for signed adjustment shares (unit-testable).
     */
    public static void validateAdjustmentTotalAndShares(BigDecimal totalAmount, List<BigDecimal> shares) {
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) == 0
                || totalAmount.scale() > 2
                || totalAmount.abs().compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ValidationException("totalAmount", "INVALID_ADJUSTMENT_AMOUNT",
                    "Adjustment amount must be non-zero (between -₹9,99,99,999.99 and +₹9,99,99,999.99) with at most 2 decimal places.");
        }
        if (shares == null || shares.isEmpty()) {
            throw new ValidationException("participants", "PARTICIPANTS_REQUIRED",
                    "At least one participant share is required for an adjustment.");
        }
        BigDecimal sum = ZERO;
        for (int i = 0; i < shares.size(); i++) {
            BigDecimal share = shares.get(i);
            if (share == null || share.scale() > 2 || share.abs().compareTo(new BigDecimal("99999999.99")) > 0) {
                throw new ValidationException("participants[" + i + "].shareAmount", "INVALID_SHARE_AMOUNT",
                        "Each adjustment share must fit DECIMAL(10,2) with at most 2 decimal places.");
            }
            sum = sum.add(share);
        }
        if (sum.compareTo(totalAmount.setScale(2, RoundingMode.UNNECESSARY)) != 0) {
            throw new ValidationException("participants", "ADJUSTMENT_SUM_MISMATCH",
                    "Sum of adjustment shares must equal the adjustment total amount.");
        }
    }

    public HistoryDtos.CreateAdjustmentResponse createAdjustment(
            int householdId,
            int originalExpenseId,
            int actorId,
            HistoryDtos.CreateAdjustmentRequest req) throws SQLException {

        if (req == null) {
            throw new ValidationException("body", "EMPTY_BODY", "Adjustment request cannot be empty.");
        }

        List<BigDecimal> shareValues = new ArrayList<>();
        if (req.participants != null) {
            for (HistoryDtos.AdjustmentParticipantInput p : req.participants) {
                BigDecimal val = (p == null) ? null : (p.shareAmount != null ? p.shareAmount : p.inputValue);
                shareValues.add(val);
            }
        }
        validateAdjustmentTotalAndShares(req.totalAmount, shareValues);

        String notes = (req.notes == null || req.notes.isBlank()) ? null : req.notes.trim();
        if (notes == null) {
            throw new ValidationException("notes", "ADJUSTMENT_REASON_REQUIRED",
                    "A reason/note explaining the adjustment is required.");
        }
        if (notes.length() > 500) {
            throw new ValidationException("notes", "NOTES_TOO_LONG", "Notes must not exceed 500 characters.");
        }

        BigDecimal totalAmount = req.totalAmount.setScale(2, RoundingMode.UNNECESSARY);

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            HouseholdMember actor = memberDao.findActiveByHouseholdAndUser(conn, householdId, actorId)
                    .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                            "You are not an active member of this household."));

            Expense original = expenseDao.findByIdForUpdate(conn, householdId, originalExpenseId)
                    .orElseThrow(() -> new NotFoundException("expenseId", "EXPENSE_NOT_FOUND",
                            "Original expense not found in this household."));

            if (original.isDeleted()) {
                throw new ConflictException("expenseId", "EXPENSE_DELETED",
                        "Cannot create an adjustment for a deleted expense.");
            }
            if (!Expense.TYPE_REGULAR.equals(original.getExpenseType())) {
                throw new ConflictException("expenseId", "NOT_REGULAR_EXPENSE",
                        "Adjustments can only reference a REGULAR expense.");
            }
            if (original.getCreatedBy() != actorId) {
                throw new ForbiddenException("EXPENSE_CREATOR_ONLY",
                        "Only the creator of the original expense can record an adjustment.");
            }

            int paidBy = (req.paidBy != null && req.paidBy > 0) ? req.paidBy : original.getPaidBy();
            memberDao.findActiveByHouseholdAndUser(conn, householdId, paidBy)
                    .orElseThrow(() -> new NotFoundException("paidBy", "PAYER_NOT_IN_HOUSEHOLD",
                            "Adjustment payer must be an active member of this household."));

            // Validate participant uniqueness and active membership
            Set<Integer> seen = new HashSet<>();
            List<HouseholdMember> participants = new ArrayList<>();
            for (HistoryDtos.AdjustmentParticipantInput p : req.participants) {
                if (p == null || p.userId == null || p.userId <= 0) {
                    throw new ValidationException("participants", "INVALID_PARTICIPANT",
                            "Each participant must have a valid userId.");
                }
                if (!seen.add(p.userId)) {
                    throw new ValidationException("participants", "DUPLICATE_PARTICIPANT",
                            "A participant cannot appear more than once.");
                }
                HouseholdMember member = memberDao.findActiveByHouseholdAndUser(conn, householdId, p.userId)
                        .orElseThrow(() -> new NotFoundException("participants", "PARTICIPANT_NOT_IN_HOUSEHOLD",
                                "Every participant must be an active member of this household."));
                participants.add(member);
            }

            String desc = (req.description == null || req.description.isBlank())
                    ? "Adjustment: " + original.getDescription()
                    : req.description.trim();
            if (desc.length() > 200) {
                desc = desc.substring(0, 200);
            }

            // Preserve original expense date so adjustment attributes to original month!
            Expense adj = new Expense();
            adj.setHouseholdId(householdId);
            adj.setCreatedBy(actorId);
            adj.setPaidBy(paidBy);
            adj.setExpenseType(Expense.TYPE_ADJUSTMENT);
            adj.setReferenceExpenseId(originalExpenseId);
            adj.setDescription(desc);
            adj.setCategory(original.getCategory());
            adj.setTotalAmount(totalAmount);
            adj.setSplitModule(original.getSplitModule());
            adj.setSplitMethod("EXACT");
            adj.setCriterionId(original.getCriterionId());
            adj.setExpenseDate(original.getExpenseDate());
            adj.setNotes(notes);

            int adjustmentId = expenseDao.insert(conn, adj);

            List<FairnessDtos.FairnessSplitResponse> splitResponses = new ArrayList<>();
            for (int i = 0; i < participants.size(); i++) {
                HouseholdMember p = participants.get(i);
                BigDecimal share = shareValues.get(i).setScale(2, RoundingMode.UNNECESSARY);
                String flag = p.getUserId() == paidBy
                        ? ExpenseSplit.SETTLEMENT_SELF_PAID
                        : ExpenseSplit.SETTLEMENT_UNSETTLED;

                ExpenseSplit split = new ExpenseSplit();
                split.setExpenseId(adjustmentId);
                split.setUserId(p.getUserId());
                split.setInputValue(share);
                split.setShareAmount(share);
                split.setSettlementFlag(flag);

                int splitId = expenseDao.insertSplitReturningId(conn, split);
                splitResponses.add(new FairnessDtos.FairnessSplitResponse(
                        splitId, p.getUserId(), p.getFullName(), share, share, flag));
            }

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    actorId,
                    "ADJUSTMENT",
                    adjustmentId,
                    "CREATE",
                    actor.getFullName() + " recorded adjustment of ₹" + totalAmount.toPlainString()
                            + " for expense #" + originalExpenseId + " (" + original.getDescription() + ").",
                    JsonUtil.toJson(Map.of(
                            "originalExpenseId", originalExpenseId,
                            "originalAmount", original.getTotalAmount(),
                            "originalExpenseDate", original.getExpenseDate().toString()
                    )),
                    JsonUtil.toJson(Map.of(
                            "adjustmentExpenseId", adjustmentId,
                            "totalAmount", totalAmount,
                            "notes", notes
                    ))
            ));

            List<Integer> activeUserIds = memberDao.findActiveUserIds(conn, householdId);
            String title = "Expense Adjustment Recorded";
            String msg = actor.getFullName() + " recorded an adjustment of ₹" + totalAmount.toPlainString()
                    + " linked to \"" + original.getDescription() + "\".";
            for (Integer recipientId : activeUserIds) {
                if (recipientId != actorId) {
                    Notification n = new Notification(householdId, recipientId, Notification.TYPE_EXPENSE_ADDED, title, msg);
                    n.setExpenseId(adjustmentId);
                    notificationDao.insert(conn, n);
                }
            }

            // Evaluate budget for the ORIGINAL expense's month
            LocalDate attributedDate = original.getExpenseDate().toLocalDate();
            BudgetDtos.BudgetAlertSummary budgetStatus =
                    budgetService.evaluateBudgetInTransaction(conn, householdId, attributedDate, adjustmentId);

            conn.commit();

            HistoryDtos.CreateAdjustmentResponse resp = new HistoryDtos.CreateAdjustmentResponse();
            resp.expenseId = adjustmentId;
            resp.referenceExpenseId = originalExpenseId;
            resp.expenseType = Expense.TYPE_ADJUSTMENT;
            resp.attributedExpenseDate = original.getExpenseDate().toString();
            resp.category = original.getCategory();
            resp.totalAmount = totalAmount;
            resp.notes = notes;
            resp.splits = splitResponses;
            resp.budgetStatus = budgetStatus;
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
     * Full expense detail matching docs/api-contract.md (includes allocation locks & linked adjustments).
     */
    public HistoryDtos.ExpenseDetailResponse getExpenseDetail(
            int householdId, int expenseId, int actorId) throws SQLException {
        return getExpenseDetail(householdId, expenseId, actorId, (List<HouseholdMemberDao.MembershipPeriod>) null);
    }

    public HistoryDtos.ExpenseDetailResponse getExpenseDetail(
            int householdId, int expenseId, int actorId,
            List<HouseholdMemberDao.MembershipPeriod> historicalPeriods) throws SQLException {
        boolean isHistoricalView = historicalPeriods != null;
        try (Connection conn = DBConnection.getConnection()) {
            if (!isHistoricalView) {
                memberDao.findActiveByHouseholdAndUser(conn, householdId, actorId)
                        .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                                "You are not an active member of this household."));
            }

            Expense expense = expenseDao.findById(conn, householdId, expenseId)
                    .orElseThrow(() -> new NotFoundException("expense", "EXPENSE_NOT_FOUND",
                            "Expense not found in this household."));

            if (isHistoricalView && !ExpenseDao.isTimestampInPeriods(expense.getCreatedAt(), historicalPeriods)) {
                throw new ForbiddenException("OUTSIDE_MEMBERSHIP_PERIOD",
                        "Former members cannot view expenses created outside their membership period(s).");
            }

            return buildExpenseDetailResponse(conn, householdId, expenseId, actorId, expense, isHistoricalView, historicalPeriods);
        }
    }

    public HistoryDtos.ExpenseDetailResponse getExpenseDetail(
            int householdId, int expenseId, int actorId, java.sql.Timestamp historicalCutoff) throws SQLException {
        boolean isHistoricalView = historicalCutoff != null;
        List<HouseholdMemberDao.MembershipPeriod> periods = isHistoricalView
                ? List.of(new HouseholdMemberDao.MembershipPeriod(new java.sql.Timestamp(0L), historicalCutoff))
                : null;
        return getExpenseDetail(householdId, expenseId, actorId, periods);
    }

    private HistoryDtos.ExpenseDetailResponse buildExpenseDetailResponse(
            Connection conn,
            int householdId,
            int expenseId,
            int actorId,
            Expense expense,
            boolean isHistoricalView,
            List<HouseholdMemberDao.MembershipPeriod> historicalPeriods) throws SQLException {
            List<ExpenseSplit> splits = expenseDao.findSplitsByExpenseId(conn, expenseId);
            Map<Integer, SettlementDtos.SplitAllocationTotals> totalsMap =
                    allocationDao.findTotalsByExpenseId(conn, expenseId);
            boolean hasAllocations = expenseDao.hasSettlementAllocations(conn, expenseId);
            boolean hasActiveOrVerifiedAllocations = expenseDao.hasActiveOrVerifiedAllocations(conn, expenseId);

            List<Expense> adjRows = expenseDao.findAdjustmentsByReferenceId(conn, householdId, expenseId);
            if (isHistoricalView) {
                adjRows = adjRows.stream()
                        .filter(a -> ExpenseDao.isTimestampInPeriods(a.getCreatedAt(), historicalPeriods))
                        .toList();
            }
            boolean hasAdjustments = !adjRows.isEmpty();

            // Net adjustments per participant for accurate remainingDue on split rows
            java.util.Map<Integer, BigDecimal> adjByUser = new java.util.HashMap<>();
            List<HistoryDtos.AdjustmentSummary> adjustments = new ArrayList<>(adjRows.size());
            for (Expense adj : adjRows) {
                HistoryDtos.AdjustmentSummary as = new HistoryDtos.AdjustmentSummary();
                as.expenseId = adj.getExpenseId();
                as.referenceExpenseId = adj.getReferenceExpenseId();
                as.description = adj.getDescription();
                as.category = adj.getCategory();
                as.totalAmount = adj.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
                as.paidBy = adj.getPaidBy();
                as.createdBy = adj.getCreatedBy();
                as.expenseDate = adj.getExpenseDate().toString();
                as.notes = adj.getNotes();
                as.createdAt = adj.getCreatedAt();

                List<ExpenseSplit> adjSplits = expenseDao.findSplitsByExpenseId(conn, adj.getExpenseId());
                List<FairnessDtos.FairnessSplitResponse> adjSplitResp = new ArrayList<>(adjSplits.size());
                for (ExpenseSplit sp : adjSplits) {
                    BigDecimal share = sp.getShareAmount() == null ? ZERO : sp.getShareAmount().setScale(2, RoundingMode.HALF_UP);
                    adjByUser.merge(sp.getUserId(), share, BigDecimal::add);
                    adjSplitResp.add(new FairnessDtos.FairnessSplitResponse(
                            sp.getSplitId(), sp.getUserId(), sp.getUserName(),
                            sp.getInputValue(), share, sp.getSettlementFlag()));
                }
                as.splits = adjSplitResp;
                adjustments.add(as);
            }

            List<HistoryDtos.SplitDetailResponse> splitDetails = new ArrayList<>(splits.size());
            for (ExpenseSplit s : splits) {
                SettlementDtos.SplitAllocationTotals totals = totalsMap.getOrDefault(
                        s.getSplitId(), new SettlementDtos.SplitAllocationTotals(s.getSplitId(), ZERO, ZERO));
                BigDecimal share = s.getShareAmount().setScale(2, RoundingMode.HALF_UP);
                BigDecimal effectiveShare = share.add(adjByUser.getOrDefault(s.getUserId(), ZERO)).setScale(2, RoundingMode.HALF_UP);
                if (effectiveShare.compareTo(BigDecimal.ZERO) < 0) {
                    effectiveShare = ZERO;
                }
                BigDecimal rem = effectiveShare.subtract(totals.verifiedAllocated).setScale(2, RoundingMode.HALF_UP);
                if (rem.compareTo(BigDecimal.ZERO) < 0) {
                    rem = ZERO;
                }

                HistoryDtos.SplitDetailResponse sd = new HistoryDtos.SplitDetailResponse();
                sd.splitId = s.getSplitId();
                sd.userId = s.getUserId();
                sd.fullName = s.getUserName();
                sd.inputValue = s.getInputValue();
                sd.shareAmount = share;
                sd.settlementFlag = s.getSettlementFlag();
                sd.verifiedAllocated = totals.verifiedAllocated;
                sd.unverifiedAllocated = totals.unverifiedAllocated;
                sd.remainingDue = s.getUserId() == expense.getPaidBy() ? ZERO : rem;
                splitDetails.add(sd);
            }

            boolean isCreator = expense.getCreatedBy() == actorId;
            boolean isRegular = Expense.TYPE_REGULAR.equals(expense.getExpenseType());
            boolean editable = !isHistoricalView && isCreator && isRegular && !hasAllocations && !hasAdjustments;
            boolean deletable = !isHistoricalView && isCreator && isRegular && !hasActiveOrVerifiedAllocations && !hasAdjustments;
            boolean adjustable = !isHistoricalView && isCreator && isRegular && !expense.isDeleted();
            String lockReason = null;
            if (isHistoricalView) {
                lockReason = "Read-only historical record from your past membership period.";
            } else if (!isRegular) {
                lockReason = "Adjustment records cannot be edited or deleted directly.";
            } else if (hasActiveOrVerifiedAllocations) {
                lockReason = "Locked because active or verified payments reference this expense's splits.";
            } else if (hasAdjustments) {
                lockReason = "Locked because linked adjustment(s) exist. Cannot edit or delete this expense.";
            } else if (hasAllocations) {
                lockReason = "Cannot edit split rows referenced by past cancelled/rejected payment records. Soft-delete is still allowed.";
            } else if (!isCreator) {
                lockReason = "Only the expense creator can edit or delete this expense.";
            }

            HistoryDtos.ExpenseDetailResponse resp = new HistoryDtos.ExpenseDetailResponse();
            resp.expenseId = expense.getExpenseId();
            resp.householdId = expense.getHouseholdId();
            resp.createdBy = expense.getCreatedBy();
            resp.createdByName = expense.getCreatedByName();
            resp.paidBy = expense.getPaidBy();
            resp.paidByName = expense.getPaidByName();
            resp.expenseType = expense.getExpenseType();
            resp.referenceExpenseId = expense.getReferenceExpenseId();
            resp.description = expense.getDescription();
            resp.category = expense.getCategory();
            resp.totalAmount = expense.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
            resp.splitModule = expense.getSplitModule();
            resp.splitMethod = expense.getSplitMethod();
            resp.criterionId = expense.getCriterionId();
            resp.criterionName = expense.getCriterionName();
            resp.unitLabel = expense.getUnitLabel();
            resp.expenseDate = expense.getExpenseDate().toString();
            resp.notes = expense.getNotes();
            resp.isDeleted = expense.isDeleted();
            resp.createdAt = expense.getCreatedAt();
            resp.updatedAt = expense.getUpdatedAt();
            resp.canEdit = editable;
            resp.canDelete = deletable;
            resp.canAdjust = adjustable;
            resp.lockReason = lockReason;
            resp.splits = splitDetails;
            resp.adjustments = adjustments;
            return resp;
    }

    /**
     * Filtered expense listing supporting M2/M9 query parameters while matching ExpenseDtos.ExpenseListItem.
     */
    public List<ExpenseDtos.ExpenseListItem> listExpensesFiltered(
            int householdId,
            int actorId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            int page,
            int size) throws SQLException {
        return listExpensesFiltered(
                householdId, actorId, year, month, category, splitModule, paidBy, includeDeleted,
                (List<HouseholdMemberDao.MembershipPeriod>) null, page, size);
    }

    public List<ExpenseDtos.ExpenseListItem> listExpensesFiltered(
            int householdId,
            int actorId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            List<HouseholdMemberDao.MembershipPeriod> historicalPeriods,
            int page,
            int size) throws SQLException {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            if (historicalPeriods == null) {
                memberDao.findActiveByHouseholdAndUser(conn, householdId, actorId)
                        .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                                "You are not an active member of this household."));
            }

            List<Expense> expenses = expenseDao.findByHouseholdFiltered(
                    conn, householdId, year, month, category, splitModule, paidBy, includeDeleted, historicalPeriods, offset, safeSize);
            List<ExpenseDtos.ExpenseListItem> items = new ArrayList<>(expenses.size());
            for (Expense e : expenses) {
                List<ExpenseSplit> splits = expenseDao.findSplitsByExpenseId(conn, e.getExpenseId());
                List<ExpenseDtos.SplitResponse> splitResp = new ArrayList<>(splits.size());
                for (ExpenseSplit s : splits) {
                    splitResp.add(new ExpenseDtos.SplitResponse(
                            s.getUserId(), s.getUserName(), s.getInputValue(), s.getShareAmount(), s.getSettlementFlag()));
                }
                items.add(com.splitsphere.service.split.ExpenseService.toExpenseListItem(e, splitResp));
            }
            return items;
        }
    }

    public List<ExpenseDtos.ExpenseListItem> listExpensesFiltered(
            int householdId,
            int actorId,
            Integer year,
            Integer month,
            String category,
            String splitModule,
            Integer paidBy,
            boolean includeDeleted,
            java.sql.Timestamp historicalCutoff,
            int page,
            int size) throws SQLException {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            if (historicalCutoff == null) {
                memberDao.findActiveByHouseholdAndUser(conn, householdId, actorId)
                        .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                                "You are not an active member of this household."));
            }

            List<Expense> expenses = expenseDao.findByHouseholdFiltered(
                    conn, householdId, year, month, category, splitModule, paidBy, includeDeleted, historicalCutoff, offset, safeSize);
            List<ExpenseDtos.ExpenseListItem> items = new ArrayList<>(expenses.size());
            for (Expense e : expenses) {
                List<ExpenseSplit> splits = expenseDao.findSplitsByExpenseId(conn, e.getExpenseId());
                List<ExpenseDtos.SplitResponse> splitResp = new ArrayList<>(splits.size());
                for (ExpenseSplit s : splits) {
                    splitResp.add(new ExpenseDtos.SplitResponse(
                            s.getUserId(), s.getUserName(), s.getInputValue(), s.getShareAmount(), s.getSettlementFlag()));
                }
                items.add(com.splitsphere.service.split.ExpenseService.toExpenseListItem(e, splitResp));
            }
            return items;
        }
    }
}
