package com.splitsphere.service.history;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dto.HistoryDtos;
import com.splitsphere.exception.ValidationException;

import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class HistoryService {

    private static final Set<String> VALID_ENTITY_TYPES = Set.of(
            "HOUSEHOLD",
            "MEMBER",
            "INVITATION",
            "EXPENSE",
            "ADJUSTMENT",
            "SETTLEMENT",
            "ALLOCATION",
            "PAYMENT_PROOF",
            "BUDGET"
    );

    private final ActivityLogDao activityLogDao = new ActivityLogDao();

    public HistoryDtos.HistoryPageResponse getHouseholdHistory(
            int householdId,
            String entityTypeFilter,
            Integer actorId,
            String fromRaw,
            String toRaw,
            String searchQuery,
            int page,
            int size) throws SQLException {
        return getHouseholdHistory(householdId, entityTypeFilter, actorId, fromRaw, toRaw, searchQuery,
                (List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod>) null, page, size);
    }

    public HistoryDtos.HistoryPageResponse getHouseholdHistory(
            int householdId,
            String entityTypeFilter,
            Integer actorId,
            String fromRaw,
            String toRaw,
            String searchQuery,
            List<com.splitsphere.dao.HouseholdMemberDao.MembershipPeriod> historicalPeriods,
            int page,
            int size) throws SQLException {

        String entityType = null;
        if (entityTypeFilter != null && !entityTypeFilter.isBlank()) {
            entityType = entityTypeFilter.trim().toUpperCase(Locale.ROOT);
            if (!VALID_ENTITY_TYPES.contains(entityType)) {
                throw new ValidationException("entityType", "INVALID_ENTITY_TYPE", "Invalid activity entity type.");
            }
        }

        Date fromDate = parseOptionalDate(fromRaw, "from");
        Date toDate = parseOptionalDate(toRaw, "to");
        if (fromDate != null && toDate != null && fromDate.after(toDate)) {
            throw new ValidationException("from", "INVALID_DATE_RANGE", "from date cannot be after to date.");
        }

        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            List<HistoryDtos.ActivityLogItem> items = activityLogDao.findByHouseholdFiltered(
                    conn, householdId, entityType, actorId, fromDate, toDate, searchQuery, historicalPeriods, offset, safeSize);
            long total = activityLogDao.countByHouseholdFiltered(
                    conn, householdId, entityType, actorId, fromDate, toDate, searchQuery, historicalPeriods);

            HistoryDtos.HistoryPageResponse resp = new HistoryDtos.HistoryPageResponse();
            resp.items = items;
            resp.page = safePage;
            resp.size = safeSize;
            resp.totalItems = total;
            resp.totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
            return resp;
        }
    }

    public HistoryDtos.HistoryPageResponse getHouseholdHistory(
            int householdId,
            String entityTypeFilter,
            Integer actorId,
            String fromRaw,
            String toRaw,
            String searchQuery,
            java.sql.Timestamp historicalCutoff,
            int page,
            int size) throws SQLException {

        String entityType = null;
        if (entityTypeFilter != null && !entityTypeFilter.isBlank()) {
            entityType = entityTypeFilter.trim().toUpperCase(Locale.ROOT);
            if (!VALID_ENTITY_TYPES.contains(entityType)) {
                throw new ValidationException("entityType", "INVALID_ENTITY_TYPE", "Invalid activity entity type.");
            }
        }

        Date fromDate = parseOptionalDate(fromRaw, "from");
        Date toDate = parseOptionalDate(toRaw, "to");
        if (fromDate != null && toDate != null && fromDate.after(toDate)) {
            throw new ValidationException("from", "INVALID_DATE_RANGE", "from date cannot be after to date.");
        }

        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = (safePage - 1) * safeSize;

        try (Connection conn = DBConnection.getConnection()) {
            List<HistoryDtos.ActivityLogItem> items = activityLogDao.findByHouseholdFiltered(
                    conn, householdId, entityType, actorId, fromDate, toDate, searchQuery, historicalCutoff, offset, safeSize);
            long total = activityLogDao.countByHouseholdFiltered(
                    conn, householdId, entityType, actorId, fromDate, toDate, searchQuery, historicalCutoff);

            HistoryDtos.HistoryPageResponse resp = new HistoryDtos.HistoryPageResponse();
            resp.items = items;
            resp.page = safePage;
            resp.size = safeSize;
            resp.totalItems = total;
            resp.totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / safeSize);
            return resp;
        }
    }

    private Date parseOptionalDate(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Date.valueOf(LocalDate.parse(raw.trim()));
        } catch (DateTimeParseException e) {
            throw new ValidationException(field, "INVALID_DATE", field + " must use YYYY-MM-DD format.");
        }
    }
}
