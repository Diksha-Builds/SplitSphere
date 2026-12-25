package com.splitsphere.filter;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dto.ApiResponse;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.util.JsonUtil;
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
 * endpoints. Bypasses onboarding routes (/households and /households/join) where users may
 * not belong to an active household yet.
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
        String firstSegment = remainder.contains("/")
                ? remainder.substring(0, remainder.indexOf('/'))
                : remainder;

        try {
            int householdId = ServletUtil.parsePositiveInt(firstSegment, "householdId");
            int userId = ServletUtil.requireAuthenticatedUserId(req);

            HouseholdMember activeMember;
            try (Connection conn = DBConnection.getConnection()) {
                activeMember = memberDao.findActiveByHouseholdAndUser(conn, householdId, userId)
                        .orElseThrow(() -> new ForbiddenException("NOT_HOUSEHOLD_MEMBER",
                                "You do not have active access to this household."));
            }

            req.setAttribute(ServletUtil.ATTR_ACTIVE_MEMBER, activeMember);
            chain.doFilter(request, response);
        } catch (Exception ex) {
            ServletUtil.handleException(resp, ex);
        }
    }
}
