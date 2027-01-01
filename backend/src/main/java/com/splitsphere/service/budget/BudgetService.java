package com.splitsphere.service.budget;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.ExpenseDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.MonthlyBudgetDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dto.BudgetDtos.BudgetAlertSummary;
import com.splitsphere.dto.BudgetDtos.BudgetChartsResponse;
import com.splitsphere.dto.BudgetDtos.BudgetStatusResponse;
import com.splitsphere.dto.BudgetDtos.BudgetVsActualData;
import com.splitsphere.dto.BudgetDtos.CategoryTotal;
import com.splitsphere.dto.BudgetDtos.MonthlyTrendPoint;
import com.splitsphere.dto.BudgetDtos.UpsertBudgetRequest;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.ValidationException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.MonthlyBudget;
import com.splitsphere.model.Notification;
import com.splitsphere.util.JsonUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class BudgetService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final List<String> ALL_CATEGORIES = List.of(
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

    private final MonthlyBudgetDao budgetDao = new MonthlyBudgetDao();
    private final ExpenseDao expenseDao = new ExpenseDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final NotificationDao notificationDao = new NotificationDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();

    /**
     * Pure calculation helper for unit testing budget metrics and threshold transitions.
     */
    public record BudgetMetrics(
            BigDecimal remainingAmount,
            BigDecimal exceededAmount,
            BigDecimal utilizationPercent,
            boolean exceeded,
            boolean shouldTriggerAlert,
            boolean shouldResetEvent) {
    }

    public static BudgetMetrics evaluateMetrics(
            BigDecimal budgetAmount,
            BigDecimal totalSpent,
            boolean currentlyExceededEventActive) {

        BigDecimal safeSpent = totalSpent == null ? ZERO : totalSpent.setScale(2, RoundingMode.HALF_UP);
        if (budgetAmount == null || budgetAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return new BudgetMetrics(null, ZERO, null, false, false, false);
        }

        BigDecimal safeBudget = budgetAmount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal diff = safeBudget.subtract(safeSpent);
        boolean exceeded = safeSpent.compareTo(safeBudget) > 0;
        BigDecimal remaining = exceeded ? ZERO : diff.setScale(2, RoundingMode.HALF_UP);
        BigDecimal exceededAmt = exceeded ? safeSpent.subtract(safeBudget).setScale(2, RoundingMode.HALF_UP) : ZERO;

        BigDecimal utilization = safeSpent.compareTo(BigDecimal.ZERO) <= 0
                ? ZERO
                : safeSpent.multiply(ONE_HUNDRED).divide(safeBudget, 2, RoundingMode.HALF_UP);

        boolean shouldTriggerAlert = exceeded && !currentlyExceededEventActive;
        boolean shouldResetEvent = !exceeded && currentlyExceededEventActive;

        return new BudgetMetrics(
                remaining,
                exceededAmt,
                utilization,
                exceeded,
                shouldTriggerAlert,
                shouldResetEvent
        );
    }

    public static void validatePeriod(int year, int month) {
        if (year < 2024 || year > 2100) {
            throw new ValidationException("year", "INVALID_YEAR", "Budget year must be between 2024 and 2100.");
        }
        if (month < 1 || month > 12) {
            throw new ValidationException("month", "INVALID_MONTH", "Budget month must be between 1 and 12.");
        }
    }

    public BudgetStatusResponse upsertBudget(
            int householdId,
            HouseholdMember actor,
            int year,
            int month,
            UpsertBudgetRequest req) throws SQLException {

        if (!actor.isAdmin()) {
            throw new ForbiddenException("ADMIN_REQUIRED", "Only the household ADMIN can update monthly budgets.");
        }
        validatePeriod(year, month);

        if (req == null || req.budgetAmount == null
                || req.budgetAmount.compareTo(BigDecimal.ZERO) <= 0
                || req.budgetAmount.scale() > 2
                || req.budgetAmount.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new ValidationException(
                    "budgetAmount",
                    "INVALID_BUDGET_AMOUNT",
                    "Budget amount must be between ₹0.01 and ₹9,99,99,999.99 with at most 2 decimal places."
            );
        }

        BigDecimal amount = req.budgetAmount.setScale(2, RoundingMode.HALF_UP);
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            Optional<MonthlyBudget> existingOpt =
                    budgetDao.findByHouseholdAndPeriodForUpdate(conn, householdId, year, month);

            int budgetId;
            boolean isNew = existingOpt.isEmpty();
            String oldJson = null;

            if (isNew) {
                budgetId = budgetDao.insert(conn, householdId, year, month, amount, actor.getUserId());
            } else {
                MonthlyBudget existing = existingOpt.get();
                budgetId = existing.getBudgetId();
                oldJson = JsonUtil.toJson(Map.of(
                        "budgetAmount", existing.getBudgetAmount(),
                        "year", year,
                        "month", month
                ));
                budgetDao.updateAmount(conn, budgetId, amount, actor.getUserId());
            }

            Map<String, Object> newVals = new LinkedHashMap<>();
            newVals.put("budgetAmount", amount);
            newVals.put("year", year);
            newVals.put("month", month);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    actor.getUserId(),
                    "BUDGET",
                    budgetId,
                    isNew ? "CREATE" : "UPDATE",
                    String.format("%s monthly budget for %04d-%02d to ₹%s.",
                            isNew ? "Set" : "Updated", year, month, amount.toPlainString()),
                    oldJson,
                    JsonUtil.toJson(newVals)
            ));

            // Re-evaluate crossing-event guard after limit change
            evaluateBudgetInTransaction(conn, householdId, year, month, null);

            MonthlyBudget updated = budgetDao.findByHouseholdAndPeriod(conn, householdId, year, month)
                    .orElseThrow(() -> new IllegalStateException("Saved budget could not be reloaded."));
            BigDecimal totalSpent = expenseDao.sumMonthlySpend(conn, householdId, year, month);

            conn.commit();
            return buildStatusResponse(householdId, year, month, updated, totalSpent);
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

    public BudgetStatusResponse getBudgetStatus(int householdId, int year, int month) throws SQLException {
        validatePeriod(year, month);
        try (Connection conn = DBConnection.getConnection()) {
            MonthlyBudget budget = budgetDao.findByHouseholdAndPeriod(conn, householdId, year, month).orElse(null);
            BigDecimal totalSpent = expenseDao.sumMonthlySpend(conn, householdId, year, month);
            return buildStatusResponse(householdId, year, month, budget, totalSpent);
        }
    }

    public BudgetChartsResponse getBudgetCharts(int householdId, int year, int month) throws SQLException {
        validatePeriod(year, month);
        try (Connection conn = DBConnection.getConnection()) {
            MonthlyBudget budget = budgetDao.findByHouseholdAndPeriod(conn, householdId, year, month).orElse(null);
            BigDecimal totalSpent = expenseDao.sumMonthlySpend(conn, householdId, year, month);
            BigDecimal budgetAmount = budget == null ? null : budget.getBudgetAmount().setScale(2, RoundingMode.HALF_UP);
            BudgetMetrics metrics = evaluateMetrics(budgetAmount, totalSpent,
                    budget != null && budget.isExceededEventActive());

            Map<String, BigDecimal> categoryMap = expenseDao.sumMonthlySpendByCategory(conn, householdId, year, month);
            List<CategoryTotal> categoryBreakdown = new ArrayList<>();
            for (String cat : ALL_CATEGORIES) {
                BigDecimal spent = categoryMap.getOrDefault(cat, ZERO);
                categoryBreakdown.add(new CategoryTotal(cat, categoryLabel(cat), spent));
            }

            YearMonth targetYm = YearMonth.of(year, month);
            YearMonth startYm = targetYm.minusMonths(5);
            Date startDate = Date.valueOf(startYm.atDay(1));
            Date endDate = Date.valueOf(targetYm.atEndOfMonth());
            int startKey = startYm.getYear() * 100 + startYm.getMonthValue();
            int endKey = targetYm.getYear() * 100 + targetYm.getMonthValue();

            Map<String, BigDecimal> spendByMonth = expenseDao.sumSpendByMonthRange(conn, householdId, startDate, endDate);
            Map<String, BigDecimal> budgetByMonth = budgetDao.findAmountsInRange(conn, householdId, startKey, endKey);

            List<MonthlyTrendPoint> trend = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                YearMonth ym = startYm.plusMonths(i);
                String key = String.format("%04d-%02d", ym.getYear(), ym.getMonthValue());
                String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + ym.getYear();
                BigDecimal bAmt = budgetByMonth.get(key);
                if (bAmt != null) {
                    bAmt = bAmt.setScale(2, RoundingMode.HALF_UP);
                }
                BigDecimal sAmt = spendByMonth.getOrDefault(key, ZERO);
                trend.add(new MonthlyTrendPoint(ym.getYear(), ym.getMonthValue(), label, bAmt, sAmt));
            }

            BudgetChartsResponse resp = new BudgetChartsResponse();
            resp.year = year;
            resp.month = month;
            resp.budgetVsActual = new BudgetVsActualData(
                    budgetAmount,
                    totalSpent.setScale(2, RoundingMode.HALF_UP),
                    metrics.remainingAmount(),
                    metrics.exceededAmount()
            );
            resp.categoryBreakdown = categoryBreakdown;
            resp.monthlyTrend = trend;
            return resp;
        }
    }

    /**
     * Evaluates the monthly budget inside an existing transaction (used by M2, M3, M9 adjustments,
     * and budget updates). Enforces once-per-crossing alert guard using exceeded_event_active.
     */
    public BudgetAlertSummary evaluateBudgetInTransaction(
            Connection conn,
            int householdId,
            int year,
            int month,
            Integer triggerExpenseId) throws SQLException {

        BigDecimal totalSpent = expenseDao.sumMonthlySpend(conn, householdId, year, month);
        Optional<MonthlyBudget> budgetOpt =
                budgetDao.findByHouseholdAndPeriodForUpdate(conn, householdId, year, month);

        if (budgetOpt.isEmpty()) {
            return new BudgetAlertSummary(null, totalSpent, false, false);
        }

        MonthlyBudget budget = budgetOpt.get();
        BudgetMetrics metrics = evaluateMetrics(
                budget.getBudgetAmount(), totalSpent, budget.isExceededEventActive());

        boolean alertTriggered = false;
        if (metrics.shouldTriggerAlert()) {
            budgetDao.updateExceededState(conn, budget.getBudgetId(), true, true);
            List<Integer> activeUserIds = memberDao.findActiveUserIds(conn, householdId);
            String title = String.format("Monthly Budget Exceeded (%04d-%02d)", year, month);
            String msg = String.format(
                    "Household spending reached ₹%s, exceeding the ₹%s budget by ₹%s.",
                    totalSpent.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    budget.getBudgetAmount().setScale(2, RoundingMode.HALF_UP).toPlainString(),
                    metrics.exceededAmount().toPlainString()
            );
            for (Integer recipientId : activeUserIds) {
                Notification n = new Notification(
                        householdId,
                        recipientId,
                        Notification.TYPE_BUDGET_EXCEEDED,
                        title,
                        msg
                );
                n.setBudgetId(budget.getBudgetId());
                n.setExpenseId(triggerExpenseId);
                notificationDao.insert(conn, n);
            }
            alertTriggered = true;
        } else if (metrics.shouldResetEvent()) {
            budgetDao.updateExceededState(conn, budget.getBudgetId(), false, false);
        }

        return new BudgetAlertSummary(
                budget.getBudgetAmount().setScale(2, RoundingMode.HALF_UP),
                totalSpent.setScale(2, RoundingMode.HALF_UP),
                metrics.exceeded(),
                alertTriggered
        );
    }

    public BudgetAlertSummary evaluateBudgetInTransaction(
            Connection conn,
            int householdId,
            LocalDate expenseDate,
            Integer triggerExpenseId) throws SQLException {
        return evaluateBudgetInTransaction(
                conn, householdId, expenseDate.getYear(), expenseDate.getMonthValue(), triggerExpenseId);
    }

    private BudgetStatusResponse buildStatusResponse(
            int householdId, int year, int month, MonthlyBudget budget, BigDecimal totalSpent) {
        BigDecimal safeSpent = totalSpent == null ? ZERO : totalSpent.setScale(2, RoundingMode.HALF_UP);
        BigDecimal budgetAmount = budget == null ? null : budget.getBudgetAmount().setScale(2, RoundingMode.HALF_UP);
        BudgetMetrics metrics = evaluateMetrics(
                budgetAmount, safeSpent, budget != null && budget.isExceededEventActive());

        BudgetStatusResponse resp = new BudgetStatusResponse();
        resp.budgetId = budget == null ? null : budget.getBudgetId();
        resp.householdId = householdId;
        resp.year = year;
        resp.month = month;
        resp.budgetAmount = budgetAmount;
        resp.totalSpent = safeSpent;
        resp.remainingAmount = metrics.remainingAmount();
        resp.exceededAmount = metrics.exceededAmount();
        resp.utilizationPercent = metrics.utilizationPercent();
        resp.hasBudget = budgetAmount != null;
        resp.isExceeded = metrics.exceeded();
        resp.exceededEventActive = budget != null && budget.isExceededEventActive();
        resp.lastExceededNotifiedAt = budget == null ? null : budget.getLastExceededNotifiedAt();
        resp.updatedBy = budget == null ? null : budget.getUpdatedBy();
        resp.updatedAt = budget == null ? null : budget.getUpdatedAt();
        return resp;
    }

    private String categoryLabel(String code) {
        return switch (code) {
            case "GROCERIES" -> "Groceries";
            case "ELECTRICITY" -> "Electricity";
            case "INTERNET" -> "Internet";
            case "RENT" -> "Rent";
            case "GAS" -> "Gas";
            case "WATER" -> "Water";
            case "CLEANING" -> "Supplies";
            case "MAINTENANCE" -> "Maintenance";
            case "OTHER" -> "Other";
            default -> code;
        };
    }
}
