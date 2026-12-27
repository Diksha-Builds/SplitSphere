
package com.splitsphere.service.split;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.ExpenseDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dto.ExpenseDtos;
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

public class ExpenseService {

    private final ExpenseDao expenseDao = new ExpenseDao();
    private final HouseholdMemberDao householdMemberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();
    private final BudgetService budgetService = new BudgetService();
    private final SplitCalculator splitCalculator = new SplitCalculator();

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

    /**
     * Retrieves all active expenses for a household,
     * including their participant allocations.
     */
    public List<ExpenseDtos.ExpenseListItem> getExpenses(
            int householdId,
            int actorId
    ) throws SQLException {

        try (Connection conn = DBConnection.getConnection()) {

            // Only active household members can view expenses.
            validateActiveMember(conn, householdId, actorId);

            List<Expense> expenses =
                    expenseDao.findAllByHousehold(conn, householdId);

            List<ExpenseDtos.ExpenseListItem> responses =
                    new ArrayList<>();

            for (Expense expense : expenses) {

                List<ExpenseSplit> splits =
                        expenseDao.findSplitsByExpenseId(
                                conn,
                                expense.getExpenseId()
                        );

                List<ExpenseDtos.SplitResponse> splitResponses =
                        new ArrayList<>();

                for (ExpenseSplit split : splits) {

                    splitResponses.add(
                            new ExpenseDtos.SplitResponse(
                                    split.getUserId(),
                                    split.getUserName(),
                                    split.getInputValue(),
                                    split.getShareAmount(),
                                    split.getSettlementFlag()
                            )
                    );
                }

                ExpenseDtos.ExpenseListItem item =
                        new ExpenseDtos.ExpenseListItem();

                item.expenseId = expense.getExpenseId();
                item.description = expense.getDescription();
                item.category = expense.getCategory();
                item.totalAmount = expense.getTotalAmount();
                item.paidBy = expense.getPaidBy();
                item.paidByName = splitResponses.stream()
                        .filter(s -> s.userId == expense.getPaidBy() && s.fullName != null)
                        .map(s -> s.fullName)
                        .findFirst()
                        .orElse(null);
                item.expenseType = expense.getExpenseType();
                item.splitModule = expense.getSplitModule();
                item.splitMethod = expense.getSplitMethod();
                item.expenseDate = expense.getExpenseDate().toString();
                item.notes = expense.getNotes();
                item.splits = splitResponses;

                responses.add(item);
            }

            return responses;
        }
    }

    /**
 * Retrieves one active expense for a household,
 * including its participant allocations.
 */
public ExpenseDtos.ExpenseListItem getExpense(
        int householdId,
        int expenseId,
        int actorId
) throws SQLException {

    try (Connection conn = DBConnection.getConnection()) {

        // Only active household members can view expenses.
        validateActiveMember(conn, householdId, actorId);

        Expense expense = expenseDao.findById(
                conn,
                householdId,
                expenseId
        ).orElseThrow(() -> new NotFoundException(
                "expense",
                "EXPENSE_NOT_FOUND",
                "Expense not found in this household."
        ));

        List<ExpenseSplit> splits =
                expenseDao.findSplitsByExpenseId(
                        conn,
                        expense.getExpenseId()
                );

        List<ExpenseDtos.SplitResponse> splitResponses =
                new ArrayList<>();

        for (ExpenseSplit split : splits) {

            splitResponses.add(
                    new ExpenseDtos.SplitResponse(
                            split.getUserId(),
                            split.getUserName(),
                            split.getInputValue(),
                            split.getShareAmount(),
                            split.getSettlementFlag()
                    )
            );
        }

        ExpenseDtos.ExpenseListItem item =
                new ExpenseDtos.ExpenseListItem();

        item.expenseId = expense.getExpenseId();
        item.description = expense.getDescription();
        item.category = expense.getCategory();
        item.totalAmount = expense.getTotalAmount();
        item.paidBy = expense.getPaidBy();
        item.paidByName = splitResponses.stream()
                .filter(s -> s.userId == expense.getPaidBy() && s.fullName != null)
                .map(s -> s.fullName)
                .findFirst()
                .orElse(null);
        item.expenseType = expense.getExpenseType();
        item.splitModule = expense.getSplitModule();
        item.splitMethod = expense.getSplitMethod();
        item.expenseDate = expense.getExpenseDate().toString();
        item.notes = expense.getNotes();
        item.splits = splitResponses;

        return item;
    }
}

    /**
     * Previews a standard M2 split without saving anything.
     */
    public ExpenseDtos.PreviewSplitResponse previewSplit(
            int householdId,
            int actorId,
            ExpenseDtos.CreateExpenseRequest request
    ) throws SQLException {

        validateRequest(request);

        try (Connection conn = DBConnection.getConnection()) {

            validateActiveMember(conn, householdId, actorId);

            validateActiveMember(conn, householdId, request.paidBy);

            List<HouseholdMember> participants =
                    validateParticipants(conn, householdId, request);

            List<BigDecimal> inputs = extractInputValues(request);

            List<BigDecimal> allocations = splitCalculator.calculate(
                    request.splitMethod,
                    request.totalAmount,
                    inputs
            );

            List<ExpenseDtos.SplitResponse> responses =
                    buildSplitResponses(participants, request, allocations);

            return new ExpenseDtos.PreviewSplitResponse(
                    request.totalAmount,
                    request.splitMethod.trim().toUpperCase(Locale.ROOT),
                    responses
            );
        }
    }

    /**
     * Creates an expense, its participant allocations and its activity log
     * in one database transaction.
     */
    public ExpenseDtos.CreateExpenseResponse createExpense(
            int householdId,
            int actorId,
            ExpenseDtos.CreateExpenseRequest request
    ) throws SQLException {

        validateRequest(request);

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            validateActiveMember(conn, householdId, actorId);

            validateActiveMember(conn, householdId, request.paidBy);

            List<HouseholdMember> participants =
                    validateParticipants(conn, householdId, request);

            List<BigDecimal> inputs = extractInputValues(request);

            String method = request.splitMethod.trim().toUpperCase(Locale.ROOT);

            List<BigDecimal> allocations = splitCalculator.calculate(
                    method,
                    request.totalAmount,
                    inputs
            );

            LocalDate expenseDate = parseExpenseDate(request.expenseDate);

            Expense expense = new Expense();
            expense.setHouseholdId(householdId);
            expense.setCreatedBy(actorId);
            expense.setPaidBy(request.paidBy);
            expense.setExpenseType(Expense.TYPE_REGULAR);
            expense.setReferenceExpenseId(null);
            expense.setDescription(request.description.trim());
            expense.setCategory(request.category.trim().toUpperCase(Locale.ROOT));
            expense.setTotalAmount(request.totalAmount);
            expense.setSplitModule(Expense.MODULE_M2_STANDARD);
            expense.setSplitMethod(method);
            expense.setCriterionId(null);
            expense.setExpenseDate(Date.valueOf(expenseDate));
            expense.setNotes(normalizeNotes(request.notes));

            int expenseId = expenseDao.insert(conn, expense);

            List<ExpenseDtos.SplitResponse> splitResponses =
                    new ArrayList<>();

            for (int i = 0; i < participants.size(); i++) {

                HouseholdMember participant = participants.get(i);

                BigDecimal inputValue =
                        request.participants.get(i).inputValue;

                BigDecimal shareAmount = allocations.get(i);

                String settlementFlag =
                        participant.getUserId() == request.paidBy
                                ? ExpenseSplit.SETTLEMENT_SELF_PAID
                                : ExpenseSplit.SETTLEMENT_UNSETTLED;

                ExpenseSplit split = new ExpenseSplit();
                split.setExpenseId(expenseId);
                split.setUserId(participant.getUserId());
                split.setInputValue(inputValue);
                split.setShareAmount(shareAmount);
                split.setSettlementFlag(settlementFlag);

                expenseDao.insertSplit(conn, split);

                splitResponses.add(
                        new ExpenseDtos.SplitResponse(
                                participant.getUserId(),
                                participant.getFullName(),
                                inputValue,
                                shareAmount,
                                settlementFlag
                        )
                );
            }

            String newValuesJson = JsonUtil.toJson(
                    new ExpenseDtos.CreateExpenseResponse(
                            expenseId,
                            Expense.MODULE_M2_STANDARD,
                            method,
                            request.totalAmount,
                            splitResponses
                    )
            );

            ActivityLog log = new ActivityLog(
                    householdId,
                    actorId,
                    "EXPENSE",
                    expenseId,
                    "EXPENSE_CREATED",
                    "Created expense: " + expense.getDescription(),
                    null,
                    newValuesJson
            );

            activityLogDao.insert(conn, log);

            // M8: Notify other active members of the newly added expense
            List<Integer> activeUserIds = householdMemberDao.findActiveUserIds(conn, householdId);
            String notifTitle = "New Expense Added";
            String notifMsg = "A new expense \"" + expense.getDescription() + "\" (₹"
                    + request.totalAmount.toPlainString() + ") was added.";
            for (Integer recipientId : activeUserIds) {
                if (recipientId != actorId) {
                    Notification n = new Notification(
                            householdId, recipientId, Notification.TYPE_EXPENSE_ADDED, notifTitle, notifMsg);
                    n.setExpenseId(expenseId);
                    notificationDao.insert(conn, n);
                }
            }

            // M7: Evaluate monthly budget crossing-event guard
            budgetService.evaluateBudgetInTransaction(conn, householdId, expenseDate, expenseId);

            conn.commit();

            return new ExpenseDtos.CreateExpenseResponse(
                    expenseId,
                    Expense.MODULE_M2_STANDARD,
                    method,
                    request.totalAmount,
                    splitResponses
            );

        } catch (SQLException | RuntimeException e) {

            DBConnection.rollbackQuietly(conn);
            throw e;

        } finally {

            DBConnection.restoreAutoCommitQuietly(conn);

            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException ignored) {
                    // Connection pool handles cleanup.
                }
            }
        }
    }


    /**
     * Updates a regular expense and its participant allocations.
     * Only the original creator can edit it.
     */
    public ExpenseDtos.CreateExpenseResponse updateExpense(
            int householdId,
            int expenseId,
            int actorId,
            ExpenseDtos.UpdateExpenseRequest request
    ) throws SQLException {

        ExpenseDtos.CreateExpenseRequest createRequest =
                new ExpenseDtos.CreateExpenseRequest();

        if (request != null) {
            createRequest.description = request.description;
            createRequest.category = request.category;
            createRequest.totalAmount = request.totalAmount;
            createRequest.paidBy = request.paidBy;
            createRequest.expenseDate = request.expenseDate;
            createRequest.splitMethod = request.splitMethod;
            createRequest.notes = request.notes;
            createRequest.participants = request.participants;
        }

        validateRequest(createRequest);

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            validateActiveMember(conn, householdId, actorId);

            Expense existing = expenseDao.findById(
                    conn, householdId, expenseId
            ).orElseThrow(() -> new NotFoundException(
                    "expense",
                    "EXPENSE_NOT_FOUND",
                    "Expense not found in this household."
            ));

            if (existing.getCreatedBy() != actorId) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_EDIT_FORBIDDEN",
                        "Only the expense creator can edit this expense."
                );
            }

            if (!Expense.TYPE_REGULAR.equals(existing.getExpenseType())) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_TYPE_NOT_EDITABLE",
                        "Only regular expenses can be edited."
                );
            }

            if (expenseDao.hasSettlementAllocations(conn, expenseId)) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_HAS_SETTLEMENTS",
                        "This expense cannot be edited because settlement records already reference its splits."
                );
            }

            validateActiveMember(conn, householdId, request.paidBy);

            List<HouseholdMember> participants =
                    validateParticipants(conn, householdId, createRequest);

            String method =
                    request.splitMethod.trim().toUpperCase(Locale.ROOT);

            List<BigDecimal> inputs = extractInputValues(createRequest);

            List<BigDecimal> allocations = splitCalculator.calculate(
                    method,
                    request.totalAmount,
                    inputs
            );

            Expense updated = new Expense();
            updated.setExpenseId(expenseId);
            updated.setHouseholdId(householdId);
            updated.setPaidBy(request.paidBy);
            updated.setDescription(request.description.trim());
            updated.setCategory(
                    request.category.trim().toUpperCase(Locale.ROOT)
            );
            updated.setTotalAmount(request.totalAmount);
            updated.setSplitMethod(method);
            updated.setExpenseDate(
                    Date.valueOf(parseExpenseDate(request.expenseDate))
            );
            updated.setNotes(normalizeNotes(request.notes));

            if (!expenseDao.updateExpense(conn, updated)) {
                throw new NotFoundException(
                        "expense",
                        "EXPENSE_NOT_FOUND",
                        "Expense could not be updated."
                );
            }

            expenseDao.deleteSplitsByExpenseId(conn, expenseId);

            List<ExpenseDtos.SplitResponse> splitResponses =
                    new ArrayList<>();

            for (int i = 0; i < participants.size(); i++) {

                HouseholdMember participant = participants.get(i);

                BigDecimal inputValue =
                        createRequest.participants.get(i).inputValue;

                BigDecimal shareAmount = allocations.get(i);

                String settlementFlag =
                        participant.getUserId() == request.paidBy
                                ? ExpenseSplit.SETTLEMENT_SELF_PAID
                                : ExpenseSplit.SETTLEMENT_UNSETTLED;

                ExpenseSplit split = new ExpenseSplit();
                split.setExpenseId(expenseId);
                split.setUserId(participant.getUserId());
                split.setInputValue(inputValue);
                split.setShareAmount(shareAmount);
                split.setSettlementFlag(settlementFlag);

                expenseDao.insertSplit(conn, split);

                splitResponses.add(
                        new ExpenseDtos.SplitResponse(
                                participant.getUserId(),
                                participant.getFullName(),
                                inputValue,
                                shareAmount,
                                settlementFlag
                        )
                );
            }

            ExpenseDtos.CreateExpenseResponse response =
                    new ExpenseDtos.CreateExpenseResponse(
                            expenseId,
                            Expense.MODULE_M2_STANDARD,
                            method,
                            request.totalAmount,
                            splitResponses
                    );

            ActivityLog log = new ActivityLog(
                    householdId,
                    actorId,
                    "EXPENSE",
                    expenseId,
                    "EXPENSE_UPDATED",
                    "Updated expense: " + request.description.trim(),
                    JsonUtil.toJson(existing),
                    JsonUtil.toJson(response)
            );

            activityLogDao.insert(conn, log);

            // M7: Re-evaluate budget for both previous and updated months
            budgetService.evaluateBudgetInTransaction(
                    conn, householdId, existing.getExpenseDate().toLocalDate(), expenseId);
            if (!existing.getExpenseDate().equals(updated.getExpenseDate())) {
                budgetService.evaluateBudgetInTransaction(
                        conn, householdId, updated.getExpenseDate().toLocalDate(), expenseId);
            }

            conn.commit();

            return response;

        } catch (SQLException | RuntimeException e) {

            DBConnection.rollbackQuietly(conn);
            throw e;

        } finally {

            DBConnection.restoreAutoCommitQuietly(conn);

            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException ignored) {
                    // Connection pool handles cleanup.
                }
            }
        }
    }

    /**
     * Soft-deletes a regular expense.
     * Only its original creator can delete it.
     */
    public ExpenseDtos.DeleteExpenseResponse deleteExpense(
            int householdId,
            int expenseId,
            int actorId
    ) throws SQLException {

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            validateActiveMember(conn, householdId, actorId);

            Expense existing = expenseDao.findById(
                    conn, householdId, expenseId
            ).orElseThrow(() -> new NotFoundException(
                    "expense",
                    "EXPENSE_NOT_FOUND",
                    "Expense not found in this household."
            ));

            if (existing.getCreatedBy() != actorId) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_DELETE_FORBIDDEN",
                        "Only the expense creator can delete this expense."
                );
            }

            if (!Expense.TYPE_REGULAR.equals(existing.getExpenseType())) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_TYPE_NOT_DELETABLE",
                        "Only regular expenses can be deleted."
                );
            }

            if (expenseDao.hasSettlementAllocations(conn, expenseId)) {
                throw new ValidationException(
                        "expense",
                        "EXPENSE_HAS_SETTLEMENTS",
                        "This expense cannot be deleted because settlement records already reference its splits."
                );
            }

            if (!expenseDao.softDelete(
                    conn, householdId, expenseId, actorId)) {

                throw new NotFoundException(
                        "expense",
                        "EXPENSE_NOT_FOUND",
                        "Expense could not be deleted."
                );
            }

            ActivityLog log = new ActivityLog(
                    householdId,
                    actorId,
                    "EXPENSE",
                    expenseId,
                    "EXPENSE_DELETED",
                    "Deleted expense: " + existing.getDescription(),
                    JsonUtil.toJson(existing),
                    null
            );

            activityLogDao.insert(conn, log);

            // M7: Re-evaluate budget so exceeded_event_active resets if spend drops <= budget
            budgetService.evaluateBudgetInTransaction(
                    conn, householdId, existing.getExpenseDate().toLocalDate(), null);

            conn.commit();

            return new ExpenseDtos.DeleteExpenseResponse(
                    expenseId,
                    true
            );

        } catch (SQLException | RuntimeException e) {

            DBConnection.rollbackQuietly(conn);
            throw e;

        } finally {

            DBConnection.restoreAutoCommitQuietly(conn);

            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException ignored) {
                    // Connection pool handles cleanup.
                }
            }
        }
    }

    /**
     * Validates the common expense request fields.
     */
    private void validateRequest(
            ExpenseDtos.CreateExpenseRequest request) {

        if (request == null) {
            throw new ValidationException(
                    "body",
                    "INVALID_REQUEST",
                    "Expense request cannot be empty."
            );
        }

        if (request.description == null
                || request.description.isBlank()
                || request.description.trim().length() > 200) {

            throw new ValidationException(
                    "description",
                    "INVALID_DESCRIPTION",
                    "Description is required and must not exceed 200 characters."
            );
        }

        if (request.category == null
                || !CATEGORIES.contains(
                        request.category.trim().toUpperCase(Locale.ROOT))) {

            throw new ValidationException(
                    "category",
                    "INVALID_CATEGORY",
                    "A valid expense category is required."
            );
        }

        if (request.totalAmount == null
                || request.totalAmount.compareTo(BigDecimal.ZERO) <= 0
                || request.totalAmount.scale() > 2
                || request.totalAmount.precision() > 10) {

            throw new ValidationException(
                    "totalAmount",
                    "INVALID_AMOUNT",
                    "Amount must be positive, have at most two decimal places and fit DECIMAL(10,2)."
            );
        }

        if (request.paidBy == null || request.paidBy <= 0) {
            throw new ValidationException(
                    "paidBy",
                    "INVALID_PAYER",
                    "A valid payer user ID is required."
            );
        }

        if (request.splitMethod == null
                || request.splitMethod.isBlank()) {

            throw new ValidationException(
                    "splitMethod",
                    "SPLIT_METHOD_REQUIRED",
                    "A split method is required."
            );
        }

        String method =
                request.splitMethod.trim().toUpperCase(Locale.ROOT);

        if (!Set.of("EQUAL", "EXACT", "PERCENTAGE", "SHARE")
                .contains(method)) {

            throw new ValidationException(
                    "splitMethod",
                    "UNSUPPORTED_SPLIT_METHOD",
                    "Supported methods are EQUAL, EXACT, PERCENTAGE and SHARE."
            );
        }

        if (request.expenseDate == null
                || request.expenseDate.isBlank()) {

            throw new ValidationException(
                    "expenseDate",
                    "DATE_REQUIRED",
                    "Expense date is required."
            );
        }

        parseExpenseDate(request.expenseDate);

        if (request.notes != null && request.notes.length() > 500) {
            throw new ValidationException(
                    "notes",
                    "NOTES_TOO_LONG",
                    "Notes must not exceed 500 characters."
            );
        }

        if (request.participants == null
                || request.participants.isEmpty()) {

            throw new ValidationException(
                    "participants",
                    "PARTICIPANTS_REQUIRED",
                    "At least one participant is required."
            );
        }
    }

    /**
     * Confirms that a user is an active member of the household.
     */
    private void validateActiveMember(
            Connection conn,
            int householdId,
            int userId
    ) throws SQLException {

        Optional<HouseholdMember> member =
                householdMemberDao.findActiveByHouseholdAndUser(
                        conn,
                        householdId,
                        userId
                );

        if (member.isEmpty()) {
            throw new NotFoundException(
                    "household",
                    "NOT_HOUSEHOLD_MEMBER",
                    "You are not an active member of this household."
            );
        }
    }

    /**
     * Validates participants and retrieves their active household records.
     */
    private List<HouseholdMember> validateParticipants(
            Connection conn,
            int householdId,
            ExpenseDtos.CreateExpenseRequest request
    ) throws SQLException {

        List<HouseholdMember> participants = new ArrayList<>();
        Set<Integer> seenUserIds = new HashSet<>();

        for (int i = 0; i < request.participants.size(); i++) {

            ExpenseDtos.ParticipantInput input =
                    request.participants.get(i);

            if (input == null
                    || input.userId == null
                    || input.userId <= 0) {

                throw new ValidationException(
                        "participants",
                        "INVALID_PARTICIPANT",
                        "Every participant must have a valid user ID."
                );
            }

            if (!seenUserIds.add(input.userId)) {
                throw new ValidationException(
                        "participants",
                        "DUPLICATE_PARTICIPANT",
                        "A participant cannot appear more than once."
                );
            }

            if (input.inputValue != null
                    && (input.inputValue.compareTo(BigDecimal.ZERO) < 0
                    || input.inputValue.scale() > 4
                    || input.inputValue.precision() > 10)) {

                throw new ValidationException(
                        "participants",
                        "INVALID_INPUT_VALUE",
                        "Participant input must be non-negative, have at most four decimal places and fit DECIMAL(10,4)."
                );
            }

            String method =
                    request.splitMethod.trim().toUpperCase(Locale.ROOT);

            if (!"EQUAL".equals(method) && input.inputValue == null) {
                throw new ValidationException(
                        "participants",
                        "INPUT_VALUE_REQUIRED",
                        "Input value is required for this split method."
                );
            }

            Optional<HouseholdMember> member =
                    householdMemberDao.findActiveByHouseholdAndUser(
                            conn,
                            householdId,
                            input.userId
                    );

            if (member.isEmpty()) {
                throw new NotFoundException(
                        "participants",
                        "PARTICIPANT_NOT_IN_HOUSEHOLD",
                        "Every participant must be an active member of this household."
                );
            }

            participants.add(member.get());
        }

        return participants;
    }

    /**
     * Extracts split input values in participant order.
     */
    private List<BigDecimal> extractInputValues(
            ExpenseDtos.CreateExpenseRequest request) {

        List<BigDecimal> values = new ArrayList<>();

        for (ExpenseDtos.ParticipantInput participant
                : request.participants) {

            values.add(participant.inputValue);
        }

        return values;
    }

    /**
     * Builds split responses for the preview endpoint.
     */
    private List<ExpenseDtos.SplitResponse> buildSplitResponses(
            List<HouseholdMember> participants,
            ExpenseDtos.CreateExpenseRequest request,
            List<BigDecimal> allocations) {

        List<ExpenseDtos.SplitResponse> responses =
                new ArrayList<>();

        for (int i = 0; i < participants.size(); i++) {

            HouseholdMember participant = participants.get(i);

            String settlementFlag =
                    participant.getUserId() == request.paidBy
                            ? ExpenseSplit.SETTLEMENT_SELF_PAID
                            : ExpenseSplit.SETTLEMENT_UNSETTLED;

            responses.add(
                    new ExpenseDtos.SplitResponse(
                            participant.getUserId(),
                            participant.getFullName(),
                            request.participants.get(i).inputValue,
                            allocations.get(i),
                            settlementFlag
                    )
            );
        }

        return responses;
    }

    /**
     * Parses and validates YYYY-MM-DD expense dates.
     */
    private LocalDate parseExpenseDate(String value) {

        try {
            return LocalDate.parse(value.trim());

        } catch (DateTimeParseException e) {

            throw new ValidationException(
                    "expenseDate",
                    "INVALID_DATE",
                    "Expense date must use YYYY-MM-DD format."
            );
        }
    }

    private String normalizeNotes(String notes) {

        if (notes == null || notes.isBlank()) {
            return null;
        }

        return notes.trim();
    }
}
