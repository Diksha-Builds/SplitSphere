
package com.splitsphere.servlet;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dto.ApiResponse;
import com.splitsphere.dto.ExpenseDtos;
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
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.service.household.AdminTransferService;
import com.splitsphere.service.household.HouseholdService;
import com.splitsphere.service.household.InvitationService;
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

            // M2: Preview an expense split without saving it.
            if (parts.length == 3
                    && "expenses".equals(parts[1])
                    && "preview-split".equals(parts[2])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int userId =
                        ServletUtil.requireAuthenticatedUserId(req);

                ExpenseDtos.CreateExpenseRequest body =
                        JsonUtil.readBody(
                                req, ExpenseDtos.CreateExpenseRequest.class);

                ExpenseDtos.PreviewSplitResponse preview =
                        expenseService.previewSplit(
                                householdId, userId, body);

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok(
                                "Expense split preview calculated.", preview));
                return;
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

            // M2: Retrieve a single expense with participant splits.
            if (parts.length == 3
                    && "expenses".equals(parts[1])) {

                int householdId =
                        ServletUtil.parsePositiveInt(parts[0], "householdId");

                int expenseId =
                        ServletUtil.parsePositiveInt(parts[2], "expenseId");

                HouseholdMember activeMember = getActiveMember(req);

                ExpenseDtos.ExpenseListItem expense =
                        expenseService.getExpense(
                                householdId,
                                expenseId,
                                activeMember.getUserId());

                JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                        ApiResponse.ok("Expense retrieved.", expense));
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

                // M2: Retrieve all household expenses with participant splits.
                if ("expenses".equals(parts[1])) {

                    List<ExpenseDtos.ExpenseListItem> expenses =
                            expenseService.getExpenses(
                                    householdId,
                                    activeMember.getUserId());

                    JsonUtil.writeJson(resp, HttpServletResponse.SC_OK,
                            ApiResponse.ok(
                                    "Household expenses retrieved.",
                                    expenses));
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
