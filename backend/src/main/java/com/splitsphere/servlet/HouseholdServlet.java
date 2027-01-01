
package com.splitsphere.servlet;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.BudgetDtos;
import com.splitsphere.dto.ExpenseDtos;
import com.splitsphere.dto.FairnessDtos;
import com.splitsphere.dto.HistoryDtos;
import com.splitsphere.dto.HouseholdDtos.AddMemberRequest;
import com.splitsphere.dto.HouseholdDtos.CreateHouseholdRequest;
import com.splitsphere.dto.HouseholdDtos.CreateInvitationRequest;
import com.splitsphere.dto.HouseholdDtos.HouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.InvitationResponse;
import com.splitsphere.dto.HouseholdDtos.JoinHouseholdRequest;
import com.splitsphere.dto.HouseholdDtos.JoinHouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.LeaveHouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.MemberResponse;
import com.splitsphere.dto.HouseholdDtos.MemberStatusResponse;
import com.splitsphere.dto.HouseholdDtos.RevokeInvitationResponse;
import com.splitsphere.dto.HouseholdDtos.TransferAdminRequest;
import com.splitsphere.dto.HouseholdDtos.TransferAdminResponse;
import com.splitsphere.dto.HouseholdDtos.UpdateHouseholdRequest;
import com.splitsphere.dto.OptimizationDtos;
import com.splitsphere.dto.SettlementDtos;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.service.budget.BudgetService;
import com.splitsphere.service.fairness.FairnessService;
import com.splitsphere.service.fairness.FairnessSplitCalculator;
import com.splitsphere.service.history.AdjustmentService;
import com.splitsphere.service.history.HistoryService;
import com.splitsphere.service.household.AdminTransferService;
import com.splitsphere.service.household.HouseholdService;
import com.splitsphere.service.household.InvitationService;
import com.splitsphere.service.optimize.OptimizationService;
import com.splitsphere.service.settlement.SettlementService;
import com.splitsphere.service.split.ExpenseService;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.util.ServletUtil;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;
import java.util.List;

@WebServlet(name = "HouseholdServlet", urlPatterns = {
        "/api/v1/households",
        "/api/v1/households/*"
})
public class HouseholdServlet extends HttpServlet {

    private final HouseholdService householdService = new HouseholdService();
    private final InvitationService invitationService = new InvitationService();
    private final AdminTransferService adminTransferService =
            new AdminTransferService();
    private final ExpenseService expenseService = new ExpenseService();
    private final FairnessService fairnessService = new FairnessService();
    private final FairnessSplitCalculator fairnessCalculator = new FairnessSplitCalculator();
    private final SettlementService settlementService = new SettlementService();
    private final OptimizationService optimizationService = new OptimizationService();
    private final BudgetService budgetService = new BudgetService();
    private final HistoryService historyService = new HistoryService();
    private final AdjustmentService adjustmentService = new AdjustmentService();

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {

        if ("PATCH".equalsIgnoreCase(req.getMethod())) {
            doPatch(req, resp);
            return;
        }

        super.service(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        String[] parts = splitPath(req.getPathInfo());

        try {

            if (parts.length == 0) {

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                CreateHouseholdRequest body =
                        JsonUtil.readBody(req, CreateHouseholdRequest.class);

                HouseholdResponse created =
                        householdService.createHousehold(userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                        ApiResponse.ok(
                                "Household created successfully.", created));
                return;
            }

            if (parts.length == 1 && "join".equals(parts[0])) {

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                JoinHouseholdRequest body =
                        JsonUtil.readBody(req, JoinHouseholdRequest.class);

                JoinHouseholdResponse joined =
                        householdService.joinHousehold(userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Joined household successfully.", joined));
                return;
            }

            // M2 & M3: Preview an expense split without saving it.
            if (parts.length == 3
                    && "expenses".equals(parts[1])
                    && "preview-split".equals(parts[2])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                String rawBody = readRawBody(req);
                ExpenseDtos.CreateExpenseRequest body;
                try {
                    body = JsonUtil.fromJson(rawBody, ExpenseDtos.CreateExpenseRequest.class);
                } catch (com.google.gson.JsonSyntaxException e) {
                    throw new ValidationException("body", "INVALID_JSON", "Request body contains malformed JSON.");
                }
                if (body == null) {
                    throw new ValidationException("body", "EMPTY_BODY", "Request body cannot be empty.");
                }

                ExpenseDtos.PreviewSplitResponse preview;
                if (fairnessCalculator.supports(body.splitMethod)) {
                    FairnessDtos.CreateFairnessExpenseRequest fairnessReq;
                    try {
                        fairnessReq = JsonUtil.fromJson(rawBody, FairnessDtos.CreateFairnessExpenseRequest.class);
                    } catch (com.google.gson.JsonSyntaxException e) {
                        throw new ValidationException("body", "INVALID_JSON", "Request body contains malformed JSON.");
                    }
                    preview = fairnessService.previewFairnessSplit(householdId, userId, fairnessReq);
                } else {
                    preview = expenseService.previewSplit(householdId, userId, body);
                }

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Expense split preview calculated.", preview));
                return;
            }

            // M3: Create a fairness expense (DAYS_STAYED / CUSTOM_USAGE).
            if (parts.length == 3
                    && "expenses".equals(parts[1])
                    && "fairness".equals(parts[2])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                FairnessDtos.CreateFairnessExpenseRequest body =
                        JsonUtil.readBody(req, FairnessDtos.CreateFairnessExpenseRequest.class);

                FairnessDtos.CreateFairnessExpenseResponse created =
                        fairnessService.createFairnessExpense(householdId, userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                        ApiResponse.ok("Fairness expense recorded successfully.", created));
                return;
            }

            // M9: Record a post-verification adjustment linked to an existing expense.
            if (parts.length == 4
                    && "expenses".equals(parts[1])
                    && "adjustments".equals(parts[3])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");
                int expenseId =
                        ServletUtil.parsePositiveInt(parts[2], "expenseId");
                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                HistoryDtos.CreateAdjustmentRequest body =
                        JsonUtil.readBody(req, HistoryDtos.CreateAdjustmentRequest.class);

                HistoryDtos.CreateAdjustmentResponse created =
                        adjustmentService.createAdjustment(householdId, expenseId, userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                        ApiResponse.ok("Expense adjustment recorded successfully.", created));
                return;
            }

            // M4: Settlement lifecycle transitions (cancel / verify / reject).
            if (parts.length == 4 && "settlements".equals(parts[1])) {
                int householdId = ServletUtil.parsePositiveInt(parts[0], "householdId");
                int settlementId = ServletUtil.parsePositiveInt(parts[2], "settlementId");
                int userId = ServletUtil.requireAuthenticatedUserId(req);

                switch (parts[3]) {
                    case "cancel" -> {
                        SettlementDtos.SettlementResponse result =
                                settlementService.cancelSettlement(householdId, settlementId, userId);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok("Settlement cancelled successfully.", result));
                        return;
                    }
                    case "verify" -> {
                        SettlementDtos.ReviewSettlementRequest body =
                                readOptionalBody(req, SettlementDtos.ReviewSettlementRequest.class);
                        SettlementDtos.SettlementResponse result =
                                settlementService.verifySettlement(householdId, settlementId, userId, body);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok("Settlement verified successfully.", result));
                        return;
                    }
                    case "reject" -> {
                        SettlementDtos.ReviewSettlementRequest body =
                                readOptionalBody(req, SettlementDtos.ReviewSettlementRequest.class);
                        SettlementDtos.SettlementResponse result =
                                settlementService.rejectSettlement(householdId, settlementId, userId, body);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok("Settlement rejected.", result));
                        return;
                    }
                    default -> {
                    }
                }
            }

            // M2: Create a standard expense.
            if (parts.length == 2
                    && "expenses".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                ExpenseDtos.CreateExpenseRequest body =
                        JsonUtil.readBody(
                                req, ExpenseDtos.CreateExpenseRequest.class);

                ExpenseDtos.CreateExpenseResponse created =
                        expenseService.createExpense(
                                householdId, userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                        ApiResponse.ok(
                                "Expense created successfully.", created));
                return;
            }

            if (parts.length == 2) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                HouseholdMember activeMember = getActiveMember(req);

                switch (parts[1]) {

                    case "members" -> {

                        AddMemberRequest body =
                                JsonUtil.readBody(req, AddMemberRequest.class);

                        MemberResponse added =
                                householdService.addMemberByEmail(
                                        householdId, activeMember, body);

                        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                                ApiResponse.ok(
                                        "Member added to household.", added));
                        return;
                    }

                    case "transfer-admin" -> {

                        TransferAdminRequest body =
                                JsonUtil.readBody(
                                        req, TransferAdminRequest.class);

                        TransferAdminResponse result =
                                adminTransferService.transferAdmin(
                                        householdId, activeMember, body);

                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok(
                                        "ADMIN role transferred successfully.",
                                        result));
                        return;
                    }

                    case "leave" -> {

                        LeaveHouseholdResponse result =
                                householdService.leaveHousehold(
                                        householdId, activeMember);

                        String message = result.householdArchived
                                ? "Left household. As the last remaining member, "
                                + "the household has been archived."
                                : "Left household successfully.";

                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok(message, result));
                        return;
                    }

                    case "invitations" -> {

                        CreateInvitationRequest body =
                                readOptionalBody(
                                        req, CreateInvitationRequest.class);

                        InvitationResponse created =
                                invitationService.createInvitation(
                                        householdId, activeMember, body);

                        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                                ApiResponse.ok(
                                        "Invitation code generated.", created));
                        return;
                    }

                    case "fairness-criteria" -> {
                        FairnessDtos.CreateCriterionRequest body =
                                JsonUtil.readBody(req, FairnessDtos.CreateCriterionRequest.class);
                        FairnessDtos.CriterionResponse created =
                                fairnessService.createCriterion(householdId, activeMember.getUserId(), body);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                                ApiResponse.ok("Fairness criterion created.", created));
                        return;
                    }

                    case "settlements" -> {
                        SettlementDtos.CreateSettlementRequest body =
                                JsonUtil.readBody(req, SettlementDtos.CreateSettlementRequest.class);
                        SettlementDtos.SettlementResponse created =
                                settlementService.createSettlement(householdId, activeMember.getUserId(), body);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_CREATED,
                                ApiResponse.ok("Settlement created. Please upload payment proof.", created));
                        return;
                    }

                    default -> {
                    }
                }
            }

            throw new NotFoundException(
                    "endpoint",
                    "NOT_FOUND",
                    "Household endpoint not found.");

        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        String[] parts = splitPath(req.getPathInfo());

        // Diagnostic logging.
        getServletContext().log(
                "DEBUG HouseholdServlet pathInfo: " + req.getPathInfo());

        getServletContext().log(
                "DEBUG HouseholdServlet parts length: " + parts.length);

        getServletContext().log(
                "DEBUG HouseholdServlet parts: "
                        + java.util.Arrays.toString(parts));

        try {

            // M2 & M9: Retrieve a single expense with allocation locks & linked adjustments.
            if (parts.length == 3
                    && "expenses".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int expenseId =
                        ServletUtil.parsePositiveInt(parts[2], "expenseId");

                HouseholdMember activeMember = getActiveMember(req);
                List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> periods = getHistoricalPeriods(req);

                HistoryDtos.ExpenseDetailResponse expense =
                        adjustmentService.getExpenseDetail(
                                householdId,
                                expenseId,
                                activeMember.getUserId(),
                                periods);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Expense retrieved.", expense));
                return;
            }

            // M4: Retrieve settlement detail with allocations & proof version history.
            if (parts.length == 3 && "settlements".equals(parts[1])) {
                int householdId = ServletUtil.parsePositiveInt(parts[0], "householdId");
                int settlementId = ServletUtil.parsePositiveInt(parts[2], "settlementId");
                HouseholdMember member = getActiveMember(req);
                List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> periods = getHistoricalPeriods(req);
                Integer restrictedUser = periods != null ? member.getUserId() : null;
                SettlementDtos.SettlementResponse detail =
                        settlementService.getSettlementDetail(householdId, settlementId, restrictedUser, periods);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Settlement retrieved.", detail));
                return;
            }

            // M7: Retrieve monthly budget status.
            if (parts.length == 4 && "budgets".equals(parts[1])) {
                int householdId = ServletUtil.parsePositiveInt(parts[0], "householdId");
                int year = ServletUtil.parsePositiveInt(parts[2], "year");
                int month = ServletUtil.parsePositiveInt(parts[3], "month");
                BudgetDtos.BudgetStatusResponse status =
                        budgetService.getBudgetStatus(householdId, year, month);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Monthly budget retrieved.", status));
                return;
            }

            // M7: Retrieve pre-aggregated Chart.js budget data.
            if (parts.length == 5 && "budgets".equals(parts[1]) && "charts".equals(parts[4])) {
                int householdId = ServletUtil.parsePositiveInt(parts[0], "householdId");
                int year = ServletUtil.parsePositiveInt(parts[2], "year");
                int month = ServletUtil.parsePositiveInt(parts[3], "month");
                BudgetDtos.BudgetChartsResponse charts =
                        budgetService.getBudgetCharts(householdId, year, month);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Budget chart data retrieved.", charts));
                return;
            }

            // Retrieve household details.
            if (parts.length == 1) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                HouseholdMember activeMember = getActiveMember(req);

                HouseholdResponse household =
                        householdService.getHousehold(
                                householdId, activeMember);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Household retrieved.", household));
                return;
            }

            if (parts.length == 2) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                HouseholdMember activeMember = getActiveMember(req);

                // M2 & M9: Retrieve household expenses (optional query filters supported).
                if ("expenses".equals(parts[1])) {
                    List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> periods = getHistoricalPeriods(req);
                    if (hasExpenseFilters(req)) {
                        Integer year = parseOptionalIntParam(req, "year");
                        Integer month = parseOptionalIntParam(req, "month");
                        String category = blankToNull(req.getParameter("category"));
                        if (category != null) category = category.toUpperCase(java.util.Locale.ROOT);
                        String splitModule = blankToNull(req.getParameter("splitModule"));
                        if (splitModule != null) splitModule = splitModule.toUpperCase(java.util.Locale.ROOT);
                        Integer paidBy = parseOptionalIntParam(req, "paidBy");
                        boolean includeDeleted = "true".equalsIgnoreCase(req.getParameter("includeDeleted"));
                        int page = parseIntParamOrDefault(req, "page", 1);
                        int size = parseIntParamOrDefault(req, "size", 50);

                        List<ExpenseDtos.ExpenseListItem> expenses =
                                adjustmentService.listExpensesFiltered(
                                        householdId, activeMember.getUserId(),
                                        year, month, category, splitModule, paidBy,
                                        includeDeleted, periods, page, size);
                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok("Household expenses retrieved.", expenses));
                    } else {
                        List<ExpenseDtos.ExpenseListItem> expenses =
                                expenseService.getExpenses(
                                        householdId,
                                        activeMember.getUserId(),
                                        periods);

                        JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                                ApiResponse.ok(
                                        "Household expenses retrieved.",
                                        expenses));
                    }
                    return;
                }

                // M3: List active fairness criteria.
                if ("fairness-criteria".equals(parts[1])) {
                    List<FairnessDtos.CriterionResponse> criteria =
                            fairnessService.listCriteria(householdId, activeMember.getUserId());
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Fairness criteria retrieved.", criteria));
                    return;
                }

                // M4: Dynamically computed split-level obligations & balances.
                if ("obligations".equals(parts[1])) {
                    SettlementDtos.ObligationsResponse obligations =
                            settlementService.getObligations(householdId);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Obligations computed dynamically.", obligations));
                    return;
                }

                // M4: List settlements with optional filters.
                if ("settlements".equals(parts[1])) {
                    String status = blankToNull(req.getParameter("status"));
                    Integer payerId = parseOptionalIntParam(req, "payerId");
                    Integer payeeId = parseOptionalIntParam(req, "payeeId");
                    int page = parseIntParamOrDefault(req, "page", 1);
                    int size = parseIntParamOrDefault(req, "size", 50);
                    List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> periods = getHistoricalPeriods(req);
                    Integer restrictedUser = periods != null ? activeMember.getUserId() : null;
                    List<SettlementDtos.SettlementResponse> settlements =
                            settlementService.listSettlements(householdId, status, payerId, payeeId, restrictedUser, periods, page, size);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Settlements retrieved.", settlements));
                    return;
                }

                // M5: Read-only transaction optimization suggestions.
                if ("optimization".equals(parts[1])) {
                    OptimizationDtos.OptimizationResponse optimization =
                            optimizationService.getOptimization(householdId);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Optimization suggestions computed.", optimization));
                    return;
                }

                // M9: Paginated household activity history.
                if ("history".equals(parts[1])) {
                    String entityType = blankToNull(req.getParameter("entityType"));
                    Integer actorId = parseOptionalIntParam(req, "actorId");
                    String from = blankToNull(req.getParameter("from"));
                    String to = blankToNull(req.getParameter("to"));
                    String q = blankToNull(req.getParameter("q"));
                    int page = parseIntParamOrDefault(req, "page", 1);
                    int size = parseIntParamOrDefault(req, "size", 20);
                    List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> periods = getHistoricalPeriods(req);
                    HistoryDtos.HistoryPageResponse history =
                            historyService.getHouseholdHistory(householdId, entityType, actorId, from, to, q, periods, page, size);
                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok("Household activity history retrieved.", history));
                    return;
                }

                if ("members".equals(parts[1])) {

                    List<MemberResponse> members =
                            householdService.listMembers(householdId);

                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok(
                                    "Household members retrieved.", members));
                    return;
                }

                if ("invitations".equals(parts[1])) {

                    List<InvitationResponse> invitations =
                            invitationService.listInvitations(
                                    householdId, activeMember);

                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok(
                                    "Household invitations retrieved.",
                                    invitations));
                    return;
                }
            }

            throw new NotFoundException(
                    "endpoint",
                    "NOT_FOUND",
                    "Household endpoint not found.");

        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        String[] parts = splitPath(req.getPathInfo());

        try {
            // M2: Update an existing expense.
            if (parts.length == 3
                    && "expenses".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int expenseId =
                        ServletUtil.parsePositiveInt(parts[2], "expenseId");

                HouseholdMember activeMember = getActiveMember(req);

                ExpenseDtos.UpdateExpenseRequest body =
                        JsonUtil.readBody(
                                req, ExpenseDtos.UpdateExpenseRequest.class);

                ExpenseDtos.CreateExpenseResponse updated =
                        expenseService.updateExpense(
                                householdId,
                                expenseId,
                                activeMember.getUserId(),
                                body
                        );

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Expense updated successfully.", updated));
                return;
            }
            // M7: Create or update monthly budget (ADMIN only).
            if (parts.length == 4 && "budgets".equals(parts[1])) {
                int householdId = ServletUtil.parsePositiveInt(parts[0], "householdId");
                int year = ServletUtil.parsePositiveInt(parts[2], "year");
                int month = ServletUtil.parsePositiveInt(parts[3], "month");
                HouseholdMember activeMember = getActiveMember(req);
                BudgetDtos.UpsertBudgetRequest body =
                        JsonUtil.readBody(req, BudgetDtos.UpsertBudgetRequest.class);
                BudgetDtos.BudgetStatusResponse result =
                        budgetService.upsertBudget(householdId, activeMember, year, month, body);
                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Monthly budget saved successfully.", result));
                return;
            }

            if (parts.length == 1) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                HouseholdMember activeMember = getActiveMember(req);

                UpdateHouseholdRequest body =
                        JsonUtil.readBody(
                                req, UpdateHouseholdRequest.class);

                HouseholdResponse updated;

                try (Connection conn = DBConnection.getConnection()) {
                    updated = householdService.updateHousehold(
                            conn, householdId, activeMember, body);
                }

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Household updated successfully.", updated));
                return;
            }

            throw new NotFoundException(
                    "endpoint",
                    "NOT_FOUND",
                    "Household endpoint not found.");

        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        String[] parts = splitPath(req.getPathInfo());

        try {    
            // Soft-delete an existing expense.
            if (parts.length == 3
                    && "expenses".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int expenseId =
                        ServletUtil.parsePositiveInt(parts[2], "expenseId");

                HouseholdMember activeMember = getActiveMember(req);

                ExpenseDtos.DeleteExpenseResponse deleted =
                        expenseService.deleteExpense(
                                householdId,
                                expenseId,
                                activeMember.getUserId()
                        );

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Expense deleted successfully.", deleted));
                return;
            }

            if (parts.length == 3
                    && "members".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int targetUserId =
                        ServletUtil.parsePositiveInt(parts[2], "userId");

                HouseholdMember activeMember = getActiveMember(req);

                MemberStatusResponse result =
                        householdService.removeMember(
                                householdId, activeMember, targetUserId);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Member removed from household.", result));
                return;
            }

            throw new NotFoundException(
                    "endpoint",
                    "NOT_FOUND",
                    "Household endpoint not found.");

        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private void doPatch(HttpServletRequest req, HttpServletResponse resp)
            throws IOException {

        String[] parts = splitPath(req.getPathInfo());

        try {

            if (parts.length == 4
                    && "invitations".equals(parts[1])
                    && "revoke".equals(parts[3])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int invitationId =
                        ServletUtil.parsePositiveInt(parts[2], "invitationId");

                HouseholdMember activeMember = getActiveMember(req);

                RevokeInvitationResponse result =
                        invitationService.revokeInvitation(
                                householdId, invitationId, activeMember);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Invitation code revoked.", result));
                return;
            }

            throw new NotFoundException(
                    "endpoint",
                    "NOT_FOUND",
                    "Household endpoint not found.");

        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    private HouseholdMember getActiveMember(HttpServletRequest req) {
        return (HouseholdMember) req.getAttribute(
                ServletUtil.ATTR_ACTIVE_MEMBER);
    }

    @SuppressWarnings("unchecked")
    private List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> getHistoricalPeriods(HttpServletRequest req) {
        if (!Boolean.TRUE.equals(req.getAttribute(ServletUtil.ATTR_IS_HISTORICAL_VIEW))) {
            return null;
        }
        Object attr = req.getAttribute(ServletUtil.ATTR_HISTORICAL_PERIODS);
        if (attr instanceof List<?> list) {
            return (List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod>) list;
        }
        return List.of(); // fail-closed
    }

    private <T> T readOptionalBody(HttpServletRequest req, Class<T> clazz)
            throws IOException {

        String content = req.getReader().lines()
                .reduce("", (a, b) -> a + b);

        if (content.isBlank()) {
            return null;
        }

        try {
            return JsonUtil.fromJson(content, clazz);
        } catch (com.google.gson.JsonSyntaxException e) {
            throw new com.splitsphere.exception.ValidationException(
                    "body",
                    "INVALID_JSON",
                    "Request body contains malformed JSON.");
        }
    }

    private String readRawBody(HttpServletRequest req) throws IOException {
        String content = req.getReader().lines().reduce("", (a, b) -> a + b);
        if (content.isBlank()) {
            throw new ValidationException("body", "EMPTY_BODY", "Request body cannot be empty.");
        }
        return content;
    }

    private boolean hasExpenseFilters(HttpServletRequest req) {
        return req.getParameter("month") != null
                || req.getParameter("year") != null
                || req.getParameter("category") != null
                || req.getParameter("splitModule") != null
                || req.getParameter("paidBy") != null
                || req.getParameter("includeDeleted") != null
                || req.getParameter("page") != null
                || req.getParameter("size") != null;
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private Integer parseOptionalIntParam(HttpServletRequest req, String name) {
        String raw = req.getParameter(name);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new ValidationException(name, "INVALID_INTEGER", name + " must be a valid integer.");
        }
    }

    private int parseIntParamOrDefault(HttpServletRequest req, String name, int defaultVal) {
        Integer val = parseOptionalIntParam(req, name);
        return val == null ? defaultVal : val;
    }

    private String[] splitPath(String pathInfo) {

        if (pathInfo == null
                || pathInfo.isBlank()
                || "/".equals(pathInfo)) {
            return new String[0];
        }

        String trimmed = pathInfo.startsWith("/")
                ? pathInfo.substring(1)
                : pathInfo;

        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }

        return trimmed.isEmpty()
                ? new String[0]
                : trimmed.split("/");
    }
}
