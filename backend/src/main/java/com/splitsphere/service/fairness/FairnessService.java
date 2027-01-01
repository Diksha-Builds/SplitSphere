package com.splitsphere.service.fairness;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.ExpenseDao;
import com.splitsphere.dao.FairnessCriterionDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dto.BudgetDtos;
import com.splitsphere.dto.ExpenseDtos;
import com.splitsphere.dto.FairnessDtos;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.Expense;
import com.splitsphere.model.ExpenseSplit;
import com.splitsphere.model.FairnessCriterion;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.Notification;
import com.splitsphere.service.budget.BudgetService;
import com.splitsphere.util.JsonUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public class FairnessService {

    private static final Set<String> CATEGORIES = Set.of(
            "GROCERIES",
            "ELECTRICITY",
            "INTERNET",
            "RENT",
            "GAS",
            "WATER",
            "CLEANING",
            "MAINTENANCE",
            "OTHER"
    );

    private final FairnessCriterionDao criterionDao = new FairnessCriterionDao();
    private final ExpenseDao expenseDao = new ExpenseDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();
    private final BudgetService budgetService = new BudgetService();
    private final FairnessSplitCalculator fairnessCalculator = new FairnessSplitCalculator();

    public List<FairnessDtos.CriterionResponse> listCriteria(int householdId, int actorId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            requireActiveMember(conn, householdId, actorId);
            List<FairnessCriterion> rows = criterionDao.findActiveByHousehold(conn, householdId);
            List<FairnessDtos.CriterionResponse> result = new ArrayList<>(rows.size());
            for (FairnessCriterion c : rows) {
                result.add(toResponse(c));
            }
            return result;
        }
    }

    public FairnessDtos.CriterionResponse createCriterion(
            int householdId, int actorId, FairnessDtos.CreateCriterionRequest req) throws SQLException {

        if (req == null) {
            throw new ValidationException("body", "EMPTY_BODY", "Criterion request cannot be empty.");
        }

        String type = req.criterionType == null ? "" : req.criterionType.trim().toUpperCase(Locale.ROOT);
        if (!FairnessSplitCalculator.SUPPORTED_METHODS.contains(type)) {
            throw new ValidationException("criterionType", "INVALID_CRITERION_TYPE",
                    "criterionType must be DAYS_STAYED or CUSTOM_USAGE.");
        }

        String name = req.criterionName == null ? "" : req.criterionName.trim();
        if (name.length() < 2 || name.length() > 80) {
            throw new ValidationException("criterionName", "INVALID_LENGTH",
                    "criterionName must be between 2 and 80 characters.");
        }

        String unitLabel = req.unitLabel == null ? "" : req.unitLabel.trim();
        if (unitLabel.isEmpty() || unitLabel.length() > 30) {
            throw new ValidationException("unitLabel", "INVALID_LENGTH",
                    "unitLabel is required and must not exceed 30 characters.");
        }

        String description = (req.description == null || req.description.isBlank()) ? null : req.description.trim();
        if (description != null && description.length() > 255) {
            throw new ValidationException("description", "INVALID_LENGTH",
                    "description must not exceed 255 characters.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            requireActiveMember(conn, householdId, actorId);

            FairnessCriterion c = new FairnessCriterion();
            c.setHouseholdId(householdId);
            c.setCriterionType(type);
            c.setCriterionName(name);
            c.setUnitLabel(unitLabel);
            c.setDescription(description);
            c.setCreatedBy(actorId);

            int criterionId = criterionDao.insert(conn, c);
            c.setCriterionId(criterionId);
            c.setActive(true);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    actorId,
                    "EXPENSE",
                    criterionId,
                    "CRITERION_CREATED",
                    "Created fairness criterion: " + name + " (" + type + ").",
                    null,
                    JsonUtil.toJson(toResponse(c))
            ));

            conn.commit();
            return toResponse(c);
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

    public ExpenseDtos.PreviewSplitResponse previewFairnessSplit(
            int householdId, int actorId, FairnessDtos.CreateFairnessExpenseRequest req) throws SQLException {

        validateFairnessExpenseRequest(req, false);

        try (Connection conn = DBConnection.getConnection()) {
            requireActiveMember(conn, householdId, actorId);
            requireActiveMember(conn, householdId, req.paidBy);

            String method = req.splitMethod.trim().toUpperCase(Locale.ROOT);
            if (req.criterionId != null && req.criterionId > 0) {
                FairnessCriterion criterion = criterionDao
                        .findActiveByIdAndHousehold(conn, req.criterionId, householdId)
                        .orElseThrow(() -> new NotFoundException("criterionId", "CRITERION_NOT_FOUND",
                                "Fairness criterion not found in this household."));
                if (!criterion.getCriterionType().equals(method)) {
                    throw new ValidationException("criterionId", "CRITERION_TYPE_MISMATCH",
                            "Selected criterion type does not match splitMethod.");
                }
            }

            List<HouseholdMember> participants = validateParticipants(conn, householdId, req.participants);
            List<BigDecimal> inputs = extractInputs(req.participants);
            List<BigDecimal> allocations = fairnessCalculator.calculate(method, req.totalAmount, inputs);

            List<ExpenseDtos.SplitResponse> splits = new ArrayList<>();
            for (int i = 0; i < participants.size(); i++) {
                HouseholdMember p = participants.get(i);
                String flag = p.getUserId() == req.paidBy
                        ? ExpenseSplit.SETTLEMENT_SELF_PAID
                        : ExpenseSplit.SETTLEMENT_UNSETTLED;
                splits.add(new ExpenseDtos.SplitResponse(
                        p.getUserId(),
                        p.getFullName(),
                        inputs.get(i),
                        allocations.get(i),
                        flag
                ));
            }

            return new ExpenseDtos.PreviewSplitResponse(
                    req.totalAmount.setScale(2, RoundingMode.UNNECESSARY),
                    method,
                    splits
            );
        }
    }

    public FairnessDtos.CreateFairnessExpenseResponse createFairnessExpense(
            int householdId, int actorId, FairnessDtos.CreateFairnessExpenseRequest req) throws SQLException {

        validateFairnessExpenseRequest(req, true);
        String method = req.splitMethod.trim().toUpperCase(Locale.ROOT);
        String category = req.category.trim().toUpperCase(Locale.ROOT);
        String description = req.description.trim();
        String notes = (req.notes == null || req.notes.isBlank()) ? null : req.notes.trim();
        LocalDate expenseDate = parseDate(req.expenseDate);
        BigDecimal totalAmount = req.totalAmount.setScale(2, RoundingMode.UNNECESSARY);

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            HouseholdMember actor = requireActiveMember(conn, householdId, actorId);
            requireActiveMember(conn, householdId, req.paidBy);

            FairnessCriterion criterion = criterionDao
                    .findActiveByIdAndHousehold(conn, req.criterionId, householdId)
                    .orElseThrow(() -> new NotFoundException("criterionId", "CRITERION_NOT_FOUND",
                            "Active fairness criterion not found in this household."));

            if (!criterion.getCriterionType().equals(method)) {
                throw new ValidationException("criterionId", "CRITERION_TYPE_MISMATCH",
                        "Selected criterion type (" + criterion.getCriterionType()
                                + ") does not match splitMethod (" + method + ").");
            }

            List<HouseholdMember> participants = validateParticipants(conn, householdId, req.participants);
            List<BigDecimal> inputs = extractInputs(req.participants);
            List<BigDecimal> allocations = fairnessCalculator.calculate(method, totalAmount, inputs);

            Expense expense = new Expense();
            expense.setHouseholdId(householdId);
            expense.setCreatedBy(actorId);
            expense.setPaidBy(req.paidBy);
            expense.setExpenseType(Expense.TYPE_REGULAR);
            expense.setReferenceExpenseId(null);
            expense.setDescription(description);
            expense.setCategory(category);
            expense.setTotalAmount(totalAmount);
            expense.setSplitModule(Expense.MODULE_M3_FAIRNESS);
            expense.setSplitMethod(method);
            expense.setCriterionId(criterion.getCriterionId());
            expense.setExpenseDate(Date.valueOf(expenseDate));
            expense.setNotes(notes);

            int expenseId = expenseDao.insert(conn, expense);

            List<FairnessDtos.FairnessSplitResponse> splitResponses = new ArrayList<>();
            for (int i = 0; i < participants.size(); i++) {
                HouseholdMember p = participants.get(i);
                BigDecimal inputVal = inputs.get(i);
                BigDecimal shareAmt = allocations.get(i);
                String flag = p.getUserId() == req.paidBy
                        ? ExpenseSplit.SETTLEMENT_SELF_PAID
                        : ExpenseSplit.SETTLEMENT_UNSETTLED;

                ExpenseSplit split = new ExpenseSplit();
                split.setExpenseId(expenseId);
                split.setUserId(p.getUserId());
                split.setInputValue(inputVal);
                split.setShareAmount(shareAmt);
                split.setSettlementFlag(flag);

                int splitId = expenseDao.insertSplitReturningId(conn, split);
                splitResponses.add(new FairnessDtos.FairnessSplitResponse(
                        splitId, p.getUserId(), p.getFullName(), inputVal, shareAmt, flag
                ));
            }

            FairnessDtos.CreateFairnessExpenseResponse response = new FairnessDtos.CreateFairnessExpenseResponse(
                    expenseId,
                    Expense.TYPE_REGULAR,
                    Expense.MODULE_M3_FAIRNESS,
                    method,
                    criterion.getCriterionId(),
                    totalAmount,
                    splitResponses
            );

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    actorId,
                    "EXPENSE",
                    expenseId,
                    "EXPENSE_CREATED",
                    "Created fairness expense: " + description + " (" + method + ").",
                    null,
                    JsonUtil.toJson(response)
            ));

            // Notify active household members (except creator) about the new expense
            List<Integer> activeUserIds = memberDao.findActiveUserIds(conn, householdId);
            String title = "New Fairness Expense Added";
            String msg = actor.getFullName() + " added \"" + description + "\" (₹" + totalAmount.toPlainString()
                    + ") split by " + criterion.getCriterionName() + ".";
            for (Integer recipientId : activeUserIds) {
                if (recipientId != actorId) {
                    Notification n = new Notification(householdId, recipientId, Notification.TYPE_EXPENSE_ADDED, title, msg);
                    n.setExpenseId(expenseId);
                    notificationDao.insert(conn, n);
                }
            }

            // Evaluate monthly budget crossing-event guard
            BudgetDtos.BudgetAlertSummary budgetStatus =
                    budgetService.evaluateBudgetInTransaction(conn, householdId, expenseDate, expenseId);
            response.budgetStatus = budgetStatus;

            conn.commit();
            return response;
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

    private void validateFairnessExpenseRequest(FairnessDtos.CreateFairnessExpenseRequest req, boolean requireCriterionId) {
        if (req == null) {
            throw new ValidationException("body", "INVALID_REQUEST", "Fairness expense request cannot be empty.");
        }
        if (req.description == null || req.description.isBlank() || req.description.trim().length() > 200) {
            throw new ValidationException("description", "INVALID_DESCRIPTION",
                    "Description is required and must not exceed 200 characters.");
        }
        if (req.category == null || !CATEGORIES.contains(req.category.trim().toUpperCase(Locale.ROOT))) {
            throw new ValidationException("category", "INVALID_CATEGORY", "A valid expense category is required.");
        }
        if (req.totalAmount == null
                || req.totalAmount.compareTo(BigDecimal.ZERO) <= 0
                || req.totalAmount.scale() > 2
                || req.totalAmount.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ValidationException("totalAmount", "INVALID_AMOUNT",
                    "Amount must be between ₹0.01 and ₹9,99,99,999.99 with at most 2 decimal places.");
        }
        if (req.paidBy == null || req.paidBy <= 0) {
            throw new ValidationException("paidBy", "INVALID_PAYER", "A valid payer user ID is required.");
        }
        if (!fairnessCalculator.supports(req.splitMethod)) {
            throw new ValidationException("splitMethod", "UNSUPPORTED_FAIRNESS_METHOD",
                    "Supported fairness methods are DAYS_STAYED and CUSTOM_USAGE.");
        }
        if (requireCriterionId && (req.criterionId == null || req.criterionId <= 0)) {
            throw new ValidationException("criterionId", "CRITERION_REQUIRED",
                    "A valid fairness criterionId is required.");
        }
        if (req.expenseDate == null || req.expenseDate.isBlank()) {
            throw new ValidationException("expenseDate", "DATE_REQUIRED", "Expense date is required.");
        }
        parseDate(req.expenseDate);
        if (req.notes != null && req.notes.length() > 500) {
            throw new ValidationException("notes", "NOTES_TOO_LONG", "Notes must not exceed 500 characters.");
        }
        if (req.participants == null || req.participants.isEmpty()) {
            throw new ValidationException("participants", "PARTICIPANTS_REQUIRED",
                    "At least one participant is required.");
        }
    }

    private HouseholdMember requireActiveMember(Connection conn, int householdId, int userId) throws SQLException {
        return memberDao.findActiveByHouseholdAndUser(conn, householdId, userId)
                .orElseThrow(() -> new NotFoundException("household", "NOT_HOUSEHOLD_MEMBER",
                        "User is not an active member of this household."));
    }

    private List<HouseholdMember> validateParticipants(
            Connection conn, int householdId, List<ExpenseDtos.ParticipantInput> inputs) throws SQLException {
        List<HouseholdMember> result = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < inputs.size(); i++) {
            ExpenseDtos.ParticipantInput p = inputs.get(i);
            if (p == null || p.userId == null || p.userId <= 0) {
                throw new ValidationException("participants", "INVALID_PARTICIPANT",
                        "Every participant must have a valid user ID.");
            }
            if (!seen.add(p.userId)) {
                throw new ValidationException("participants", "DUPLICATE_PARTICIPANT",
                        "A participant cannot appear more than once.");
            }
            if (p.inputValue == null) {
                throw new ValidationException("participants[" + i + "].inputValue", "INPUT_VALUE_REQUIRED",
                        "Input value is required for fairness splits.");
            }
            Optional<HouseholdMember> member = memberDao.findActiveByHouseholdAndUser(conn, householdId, p.userId);
            if (member.isEmpty()) {
                throw new NotFoundException("participants", "PARTICIPANT_NOT_IN_HOUSEHOLD",
                        "Every participant must be an active member of this household.");
            }
            result.add(member.get());
        }
        return result;
    }

    private List<BigDecimal> extractInputs(List<ExpenseDtos.ParticipantInput> inputs) {
        List<BigDecimal> list = new ArrayList<>(inputs.size());
        for (ExpenseDtos.ParticipantInput p : inputs) {
            list.add(p.inputValue);
        }
        return list;
    }

    private LocalDate parseDate(String raw) {
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new ValidationException("expenseDate", "INVALID_DATE", "Expense date must use YYYY-MM-DD format.");
        }
    }

    private FairnessDtos.CriterionResponse toResponse(FairnessCriterion c) {
        FairnessDtos.CriterionResponse r = new FairnessDtos.CriterionResponse();
        r.criterionId = c.getCriterionId();
        r.householdId = c.getHouseholdId();
        r.criterionType = c.getCriterionType();
        r.criterionName = c.getCriterionName();
        r.unitLabel = c.getUnitLabel();
        r.description = c.getDescription();
        r.createdBy = c.getCreatedBy();
        r.isActive = c.isActive();
        r.createdAt = c.getCreatedAt();
        return r;
    }
}
