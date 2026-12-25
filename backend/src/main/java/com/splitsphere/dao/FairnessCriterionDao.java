package com.splitsphere.dao;

import com.splitsphere.model.FairnessCriterion;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class FairnessCriterionDao {

    public int insert(Connection conn, FairnessCriterion criterion) throws SQLException {
        String sql = "INSERT INTO fairness_criteria "
                   + "(household_id, criterion_type, criterion_name, unit_label, description, created_by, is_active) "
                   + "VALUES (?, ?, ?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, criterion.getHouseholdId());
            ps.setString(2, criterion.getCriterionType());
            ps.setString(3, criterion.getCriterionName());
            ps.setString(4, criterion.getUnitLabel());
            if (criterion.getDescription() == null) {
                ps.setNull(5, Types.VARCHAR);
            } else {
                ps.setString(5, criterion.getDescription());
            }
            ps.setInt(6, criterion.getCreatedBy());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("Creating fairness criterion failed, no generated criterion_id returned.");
            }
        }
    }

    public List<FairnessCriterion> findActiveByHousehold(Connection conn, int householdId) throws SQLException {
        String sql = "SELECT criterion_id, household_id, criterion_type, criterion_name, unit_label, "
                   + "description, created_by, is_active, created_at "
                   + "FROM fairness_criteria "
                   + "WHERE household_id = ? AND is_active = TRUE "
                   + "ORDER BY criterion_type ASC, criterion_name ASC, criterion_id ASC";
        List<FairnessCriterion> result = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
        }
        return result;
    }

    public Optional<FairnessCriterion> findActiveByIdAndHousehold(
            Connection conn, int criterionId, int householdId) throws SQLException {
        String sql = "SELECT criterion_id, household_id, criterion_type, criterion_name, unit_label, "
                   + "description, created_by, is_active, created_at "
                   + "FROM fairness_criteria "
                   + "WHERE criterion_id = ? AND household_id = ? AND is_active = TRUE";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, criterionId);
            ps.setInt(2, householdId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    private FairnessCriterion mapRow(ResultSet rs) throws SQLException {
        FairnessCriterion c = new FairnessCriterion();
        c.setCriterionId(rs.getInt("criterion_id"));
        c.setHouseholdId(rs.getInt("household_id"));
        c.setCriterionType(rs.getString("criterion_type"));
        c.setCriterionName(rs.getString("criterion_name"));
        c.setUnitLabel(rs.getString("unit_label"));
        c.setDescription(rs.getString("description"));
        c.setCreatedBy(rs.getInt("created_by"));
        c.setActive(rs.getBoolean("is_active"));
        c.setCreatedAt(rs.getTimestamp("created_at"));
        return c;
    }
}
