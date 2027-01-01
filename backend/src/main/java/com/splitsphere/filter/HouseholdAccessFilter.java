package com.splitsphere.filter;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.util.ServletUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.Connection;

/**
 * Enforces strict single-household data isolation on all /api/v1/households/{householdId}/*
 * endpoints.
 *
 * - ACTIVE members get full role-appropriate access.
 * - LEFT / REMOVED former members retain READ-ONLY (GET) access strictly to
 *   historical records (household info, members, expenses, settlements, history)
 *   up to their `left_at` timestamp. They are blocked from all write operations
 *   and all active household operations (obligations, optimization, invitations,
 *   fairness criteria, budgets).
 *
 * Registered explicitly in web.xml immediately after AuthFilter.
 */
public class HouseholdAccessFilter implements Filter {

    private static final String HOUSEHOLDS_PREFIX = "/api/v1/households/";
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;

        String contextPath = req.getContextPath();
        String path = req.getRequestURI().substring(contextPath.length());

        // Onboarding routes do not require existing household membership
        if ("/api/v1/households".equals(path)
                || "/api/v1/households/".equals(path)
                || "/api/v1/households/join".equals(path)) {
            chain.doFilter(request, response);
            return;
        }

        if (!path.startsWith(HOUSEHOLDS_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        String remainder = path.substring(HOUSEHOLDS_PREFIX.length());
        String[] segments = remainder.split("/");
        String firstSegment = segments[0];

        try {
            int householdId = ServletUtil.parsePositiveInt(firstSegment, "householdId");
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            boolean allowHistoricalRead = "GET".equalsIgnoreCase(req.getMethod())
                    && isHistoricalReadEndpoint(segments);

            HouseholdMember member;
            boolean historicalView = false;
            java.util.List<HouseholdMemberDao.MembershipPeriod> historicalPeriods = java.util.List.of();
            try (Connection conn = DBConnection.getConnection()) {
                var activeOpt = memberDao.findActiveByHouseholdAndUser(conn, householdId, userId);
                if (activeOpt.isPresent()) {
                    member = activeOpt.get();
                } else if (allowHistoricalRead) {
                    member = memberDao.findLatestByHouseholdAndUser(conn, householdId, userId)
                            .filter(m -> !HouseholdMember.STATUS_ACTIVE.equals(m.getStatus()))
                            .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                                    "You do not have access to this household."));
                    historicalPeriods = memberDao.findHistoricalPeriodsByHouseholdAndUser(conn, householdId, userId);
                    historicalView = true;
                } else {
                    throw new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                            "You do not have active access to this household.");
                }
            }

            req.setAttribute(ServletUtil.ATTR_ACTIVE_MEMBER, member);
            req.setAttribute(ServletUtil.ATTR_IS_HISTORICAL_VIEW, historicalView);
            req.setAttribute(ServletUtil.ATTR_HISTORICAL_PERIODS, historicalPeriods);
            chain.doFilter(request, response);
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }

    /**
     * Checks whether a GET route under /api/v1/households/{id}/... is allowed
     * as read-only historical access for former (LEFT / REMOVED) members.
     */
    private boolean isHistoricalReadEndpoint(String[] segments) {
        if (segments.length == 1) {
            return true; // GET /households/{id}
        }
        String sub = segments[1];
        if (segments.length == 2) {
            return "members".equals(sub)
                    || "expenses".equals(sub)
                    || "settlements".equals(sub)
                    || "history".equals(sub);
        }
        if (segments.length == 3) {
            return "expenses".equals(sub) || "settlements".equals(sub);
        }
        return false;
    }
}
