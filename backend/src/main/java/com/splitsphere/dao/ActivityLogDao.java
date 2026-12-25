package com.splitsphere.dao;

import com.splitsphere.model.ActivityLog;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/**
 * Minimal Phase 1 insert-only DAO for activity_logs.
 * Full M9 history endpoints will be implemented in a later phase.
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
}
