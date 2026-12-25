package com.splitsphere.service.household;

import com.splitsphere.config.AppConfig;
import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.HouseholdInvitationDao;
import com.splitsphere.dto.HouseholdDtos.CreateInvitationRequest;
import com.splitsphere.dto.HouseholdDtos.InvitationResponse;
import com.splitsphere.dto.HouseholdDtos.RevokeInvitationResponse;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.HouseholdInvitation;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.util.InviteCodeUtil;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.validation.InputValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class InvitationService {

    private static final int MAX_CODE_ATTEMPTS = 10;

    private final HouseholdInvitationDao invitationDao = new HouseholdInvitationDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();

    public InvitationResponse createInvitation(int householdId, HouseholdMember actor,
                                               CreateInvitationRequest req) throws SQLException {
        requireAdmin(actor);
        Integer maxUses = req == null ? null : req.maxUses;
        Integer expiresInDays = req == null ? null : req.expiresInDays;
        InputValidator.validateInvitationOptions(maxUses, expiresInDays);

        int expiryDays = (expiresInDays != null) ? expiresInDays : AppConfig.getInvitationDefaultExpiryDays();
        int codeLength = AppConfig.getInvitationCodeLength();
        Timestamp expiresAt = Timestamp.from(Instant.now().plus(expiryDays, ChronoUnit.DAYS));

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            String code = generateUniqueCode(conn, codeLength);

            HouseholdInvitation inv = new HouseholdInvitation();
            inv.setHouseholdId(householdId);
            inv.setInviteCode(code);
            inv.setCreatedBy(actor.getUserId());
            inv.setActive(true);
            inv.setMaxUses(maxUses);
            inv.setUsedCount(0);
            inv.setExpiresAt(expiresAt);

            int invitationId = invitationDao.insert(conn, inv);
            inv.setInvitationId(invitationId);

            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("invitationId", invitationId);
            snapshot.put("maxUses", maxUses);
            snapshot.put("expiresAt", expiresAt.toInstant().toString());

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    actor.getUserId(),
                    "INVITATION",
                    invitationId,
                    "INVITE_GENERATE",
                    "Generated household invitation code.",
                    null,
                    JsonUtil.toJson(snapshot)
            ));

            conn.commit();
            return toResponse(inv);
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

    public List<InvitationResponse> listInvitations(int householdId, HouseholdMember actor) throws SQLException {
        requireAdmin(actor);
        try (Connection conn = DBConnection.getConnection()) {
            List<HouseholdInvitation> rows = invitationDao.findByHousehold(conn, householdId);
            List<InvitationResponse> result = new ArrayList<>(rows.size());
            for (HouseholdInvitation row : rows) {
                result.add(toResponse(row));
            }
            return result;
        }
    }

    public RevokeInvitationResponse revokeInvitation(int householdId, int invitationId,
                                                     HouseholdMember actor) throws SQLException {
        requireAdmin(actor);

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            HouseholdInvitation inv = invitationDao.findByIdAndHousehold(conn, invitationId, householdId)
                    .orElseThrow(() -> new NotFoundException("invitationId", "INVITATION_NOT_FOUND",
                            "Invitation code not found in this household."));

            if (inv.isActive()) {
                invitationDao.revoke(conn, invitationId, householdId);

                Map<String, Object> oldVals = Map.of("isActive", true);
                Map<String, Object> newVals = Map.of("isActive", false);

                activityLogDao.insert(conn, new ActivityLog(
                        householdId,
                        actor.getUserId(),
                        "INVITATION",
                        invitationId,
                        "INVITE_REVOKE",
                        "Revoked household invitation code.",
                        JsonUtil.toJson(oldVals),
                        JsonUtil.toJson(newVals)
                ));
            }

            conn.commit();
            return new RevokeInvitationResponse(invitationId, false);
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

    private String generateUniqueCode(Connection conn, int length) throws SQLException {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String candidate = InviteCodeUtil.generate(length);
            if (!invitationDao.existsByCode(conn, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique invitation code.");
    }

    private void requireAdmin(HouseholdMember actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("ADMIN_REQUIRED", "Only the household ADMIN can manage invitation codes.");
        }
    }

    private InvitationResponse toResponse(HouseholdInvitation inv) {
        InvitationResponse r = new InvitationResponse();
        r.invitationId = inv.getInvitationId();
        r.inviteCode = inv.getInviteCode();
        r.isActive = inv.isActive();
        r.maxUses = inv.getMaxUses();
        r.usedCount = inv.getUsedCount();
        r.expiresAt = inv.getExpiresAt();
        return r;
    }
}
