package com.splitsphere.service.household;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.HouseholdDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.NotificationDao;
import com.splitsphere.dto.HouseholdDtos.TransferAdminRequest;
import com.splitsphere.dto.HouseholdDtos.TransferAdminResponse;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.Notification;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.validation.InputValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Safely transfers household ADMIN responsibility to another active MEMBER
 * inside one atomic JDBC transaction, preserving history and notifying all members.
 */
public class AdminTransferService {

    private final HouseholdDao householdDao = new HouseholdDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();
    private final NotificationDao notificationDao = new NotificationDao();

    public TransferAdminResponse transferAdmin(int householdId, HouseholdMember currentAdmin,
                                               TransferAdminRequest req) throws SQLException {
        if (!currentAdmin.isAdmin()) {
            throw new ForbiddenException("ADMIN_REQUIRED", "Only the current household ADMIN can transfer admin rights.");
        }
        InputValidator.validatePositiveId(req == null ? null : req.newAdminUserId, "newAdminUserId");
        int targetUserId = req.newAdminUserId;

        if (targetUserId == currentAdmin.getUserId()) {
            throw new ConflictException("newAdminUserId", "SELF_TRANSFER",
                    "You are already the household ADMIN. Select another active member.");
        }

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // Lock household row so concurrent leave/transfer operations serialize safely
            householdDao.findByIdForUpdate(conn, householdId)
                    .filter(h -> h.isActive())
                    .orElseThrow(() -> new NotFoundException("householdId", "HOUSEHOLD_NOT_FOUND",
                            "Active household not found."));

            // Recheck the current user's membership and ADMIN role inside the transaction
            HouseholdMember verifiedAdmin = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, currentAdmin.getUserId())
                    .orElseThrow(() -> new ForbiddenException(
                            "NOT_HOUSEHOLD_MEMBER",
                            "You are no longer an active member of this household."
                    ));

            if (!verifiedAdmin.isAdmin()) {
                throw new ForbiddenException(
                        "ADMIN_REQUIRED",
                        "Only the current household ADMIN can transfer admin rights."
                );
            }
            HouseholdMember targetMember = memberDao.findActiveByHouseholdAndUser(conn, householdId, targetUserId)
                    .orElseThrow(() -> new NotFoundException("newAdminUserId", "MEMBER_NOT_FOUND",
                            "Target user is not an active member of this household."));

            // Swap roles while keeping original joined_at timestamps intact
            memberDao.updateRole(conn, verifiedAdmin.getMemberId(), HouseholdMember.ROLE_MEMBER);
            memberDao.updateRole(conn, targetMember.getMemberId(), HouseholdMember.ROLE_ADMIN);

            Map<String, Object> oldVals = new LinkedHashMap<>();
            oldVals.put("adminUserId", currentAdmin.getUserId());
            Map<String, Object> newVals = new LinkedHashMap<>();
            newVals.put("adminUserId", targetUserId);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    currentAdmin.getUserId(),
                    "MEMBER",
                    targetMember.getMemberId(),
                    "ADMIN_TRANSFER",
                    currentAdmin.getFullName() + " transferred ADMIN role to " + targetMember.getFullName() + ".",
                    JsonUtil.toJson(oldVals),
                    JsonUtil.toJson(newVals)
            ));

            // Insert in-app ADMIN_TRANSFERRED notification for all active household members
            List<Integer> activeUserIds = memberDao.findActiveUserIds(conn, householdId);
            String title = "Household Admin Updated";
            String message = currentAdmin.getFullName() + " transferred ADMIN responsibility to "
                    + targetMember.getFullName() + ".";

            for (Integer recipientId : activeUserIds) {
                notificationDao.insert(conn, new Notification(
                        householdId,
                        recipientId,
                        Notification.TYPE_ADMIN_TRANSFERRED,
                        title,
                        message
                ));
            }

            conn.commit();
            return new TransferAdminResponse(currentAdmin.getUserId(), targetUserId);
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
}
