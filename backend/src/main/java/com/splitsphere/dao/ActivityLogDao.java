package com.splitsphere.dao;

import com.splitsphere.dto.HistoryDtos;
import com.splitsphere.model.ActivityLog;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO for immutable household audit history (M9 activity_logs).
 */
public class ActivityLogDao {

    public void insert(Connection conn, ActivityLog log) throws SQLException {
        String sql = "INSERT INTO activity_logs "
                   + "(household_id, actor_id, entity_type, entity_id, action_type, summary, old_values_json, new_values_json) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, log.getHouseholdId());
            ps.setInt(2, log.getActorId());
            ps.setString(3, log.getEntityType());
            ps.setInt(4, log.getEntityId());
            ps.setString(5, log.getActionType());
            ps.setString(6, log.getSummary());
            if (log.getOldValuesJson() == null) {
                ps.setNull(7, Types.VARCHAR);
            } else {
                ps.setString(7, log.getOldValuesJson());
            }
            if (log.getNewValuesJson() == null) {
                ps.setNull(8, Types.VARCHAR);
            } else {
                ps.setString(8, log.getNewValuesJson());
            }
            ps.executeUpdate();
        }
    }

    public List<HistoryDtos.ActivityLogItem> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            int offset,
            int limit) throws SQLException {
        return findByHouseholdFiltered(
                conn, householdId, entityType, actorId, fromDate, toDate, searchQuery,
                (List<HouseholdMemberDao.MembershipPeriod>) null, offset, limit);
    }

    public List<HistoryDtos.ActivityLogItem> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            List<HouseholdMemberDao.MembershipPeriod> periods,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT a.log_id, a.household_id, a.actor_id, u.full_name AS actor_name, "
              + "a.entity_type, a.entity_id, a.action_type, a.summary, "
              + "a.old_values_json, a.new_values_json, a.created_at "
              + "FROM activity_logs a "
              + "JOIN users u ON u.user_id = a.actor_id "
              + "WHERE a.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);
        ExpenseDao.appendPeriodWindow(sql, params, "a.created_at", periods);
        appendFilters(sql, params, entityType, actorId, fromDate, toDate, searchQuery, null);
        sql.append("ORDER BY a.created_at DESC, a.log_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<HistoryDtos.ActivityLogItem> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    HistoryDtos.ActivityLogItem item = new HistoryDtos.ActivityLogItem();
                    item.logId = rs.getLong("log_id");
                    item.householdId = rs.getInt("household_id");
                    item.actorId = rs.getInt("actor_id");
                    item.actorName = rs.getString("actor_name");
                    item.entityType = rs.getString("entity_type");
                    item.entityId = rs.getInt("entity_id");
                    item.actionType = rs.getString("action_type");
                    item.summary = rs.getString("summary");
                    item.oldValuesJson = rs.getString("old_values_json");
                    item.newValuesJson = rs.getString("new_values_json");
                    item.createdAt = rs.getTimestamp("created_at");
                    items.add(item);
                }
            }
        }
        return items;
    }

    public List<HistoryDtos.ActivityLogItem> findByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            java.sql.Timestamp createdBefore,
            int offset,
            int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT a.log_id, a.household_id, a.actor_id, u.full_name AS actor_name, "
              + "a.entity_type, a.entity_id, a.action_type, a.summary, "
              + "a.old_values_json, a.new_values_json, a.created_at "
              + "FROM activity_logs a "
              + "JOIN users u ON u.user_id = a.actor_id "
              + "WHERE a.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);
        appendFilters(sql, params, entityType, actorId, fromDate, toDate, searchQuery, createdBefore);
        sql.append("ORDER BY a.created_at DESC, a.log_id DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<HistoryDtos.ActivityLogItem> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    HistoryDtos.ActivityLogItem item = new HistoryDtos.ActivityLogItem();
                    item.logId = rs.getLong("log_id");
                    item.householdId = rs.getInt("household_id");
                    item.actorId = rs.getInt("actor_id");
                    item.actorName = rs.getString("actor_name");
                    item.entityType = rs.getString("entity_type");
                    item.entityId = rs.getInt("entity_id");
                    item.actionType = rs.getString("action_type");
                    item.summary = rs.getString("summary");
                    item.oldValuesJson = rs.getString("old_values_json");
                    item.newValuesJson = rs.getString("new_values_json");
                    item.createdAt = rs.getTimestamp("created_at");
                    items.add(item);
                }
            }
        }
        return items;
    }

    public long countByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery) throws SQLException {
        return countByHouseholdFiltered(conn, householdId, entityType, actorId, fromDate, toDate, searchQuery,
                (List<HouseholdMemberDao.MembershipPeriod>) null);
    }

    public long countByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            List<HouseholdMemberDao.MembershipPeriod> periods) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM activity_logs a WHERE a.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);
        ExpenseDao.appendPeriodWindow(sql, params, "a.created_at", periods);
        appendFilters(sql, params, entityType, actorId, fromDate, toDate, searchQuery, null);

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    public long countByHouseholdFiltered(
            Connection conn,
            int householdId,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            java.sql.Timestamp createdBefore) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM activity_logs a WHERE a.household_id = ? ");
        List<Object> params = new ArrayList<>();
        params.add(householdId);
        appendFilters(sql, params, entityType, actorId, fromDate, toDate, searchQuery, createdBefore);

        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private void appendFilters(
            StringBuilder sql,
            List<Object> params,
            String entityType,
            Integer actorId,
            Date fromDate,
            Date toDate,
            String searchQuery,
            java.sql.Timestamp createdBefore) {
        if (createdBefore != null) {
            sql.append("AND a.created_at <= ? ");
            params.add(createdBefore);
        }
        if (entityType != null) {
            sql.append("AND a.entity_type = ? ");
            params.add(entityType);
        }
        if (actorId != null) {
            sql.append("AND a.actor_id = ? ");
            params.add(actorId);
        }
        if (fromDate != null) {
            sql.append("AND DATE(a.created_at) >= ? ");
            params.add(fromDate);
        }
        if (toDate != null) {
            sql.append("AND DATE(a.created_at) <= ? ");
            params.add(toDate);
        }
        if (searchQuery != null && !searchQuery.isBlank()) {
            sql.append("AND (a.summary LIKE ? OR a.action_type LIKE ?) ");
            String pattern = "%" + searchQuery.trim() + "%";
            params.add(pattern);
            params.add(pattern);
        }
    }
}
