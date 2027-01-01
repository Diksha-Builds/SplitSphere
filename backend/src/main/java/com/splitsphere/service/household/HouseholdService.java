
package com.splitsphere.service.household;

import com.splitsphere.config.DBConnection;
import com.splitsphere.dao.ActivityLogDao;
import com.splitsphere.dao.HouseholdDao;
import com.splitsphere.dao.HouseholdInvitationDao;
import com.splitsphere.dao.HouseholdMemberDao;
import com.splitsphere.dao.UserDao;
import com.splitsphere.dto.HouseholdDtos.AddMemberRequest;
import com.splitsphere.dto.HouseholdDtos.CreateHouseholdRequest;
import com.splitsphere.dto.HouseholdDtos.HouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.JoinHouseholdRequest;
import com.splitsphere.dto.HouseholdDtos.JoinHouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.LeaveHouseholdResponse;
import com.splitsphere.dto.HouseholdDtos.MemberResponse;
import com.splitsphere.dto.HouseholdDtos.MemberStatusResponse;
import com.splitsphere.dto.HouseholdDtos.UpdateHouseholdRequest;
import com.splitsphere.exception.ConflictException;
import com.splitsphere.exception.ForbiddenException;
import com.splitsphere.exception.NotFoundException;
import com.splitsphere.model.ActivityLog;
import com.splitsphere.model.Household;
import com.splitsphere.model.HouseholdInvitation;
import com.splitsphere.model.HouseholdMember;
import com.splitsphere.model.User;
import com.splitsphere.util.JsonUtil;
import com.splitsphere.validation.InputValidator;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HouseholdService {

    private final HouseholdDao householdDao = new HouseholdDao();
    private final HouseholdMemberDao memberDao = new HouseholdMemberDao();
    private final HouseholdInvitationDao invitationDao = new HouseholdInvitationDao();
    private final UserDao userDao = new UserDao();
    private final ActivityLogDao activityLogDao = new ActivityLogDao();

    public HouseholdResponse createHousehold(int userId, CreateHouseholdRequest req) throws SQLException {
        InputValidator.validateHouseholdInput(req.householdName, req.address);

        String name = req.householdName.trim();
        String address = InputValidator.trimOrNull(req.address);

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            if (memberDao.findActiveByUserId(conn, userId).isPresent()) {
                throw new ConflictException(
                        "household",
                        "ALREADY_IN_HOUSEHOLD",
                        "You already belong to an active household. Leave it before creating a new one."
                );
            }

            Household h = new Household();
            h.setHouseholdName(name);
            h.setAddress(address);
            h.setCurrencyCode("INR");
            h.setCreatedBy(userId);
            h.setActive(true);

            int householdId = householdDao.insert(conn, h);

            try {
                memberDao.insert(conn, householdId, userId, HouseholdMember.ROLE_ADMIN);
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException(
                        "household",
                        "ALREADY_IN_HOUSEHOLD",
                        "You already belong to an active household."
                );
            }

            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("householdName", name);
            snapshot.put("address", address);
            snapshot.put("currencyCode", "INR");

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    userId,
                    "HOUSEHOLD",
                    householdId,
                    "CREATE",
                    "Created household \"" + name + "\".",
                    null,
                    JsonUtil.toJson(snapshot)
            ));

            conn.commit();

            HouseholdResponse resp = new HouseholdResponse();
            resp.householdId = householdId;
            resp.householdName = name;
            resp.address = address;
            resp.currencyCode = "INR";
            resp.createdBy = userId;
            resp.memberCount = 1;
            resp.myRole = HouseholdMember.ROLE_ADMIN;
            resp.isActive = true;

            return resp;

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

    public JoinHouseholdResponse joinHousehold(int userId, JoinHouseholdRequest req) throws SQLException {
        String code = InputValidator.validateAndNormalizeInviteCode(req.inviteCode);

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            if (memberDao.findActiveByUserId(conn, userId).isPresent()) {
                throw new ConflictException(
                        "household",
                        "ALREADY_IN_HOUSEHOLD",
                        "You already belong to an active household. Leave it before joining another."
                );
            }

            HouseholdInvitation inv = invitationDao.findByCodeForUpdate(conn, code)
                    .orElseThrow(() -> new NotFoundException(
                            "inviteCode",
                            "INVITE_NOT_FOUND",
                            "Invitation code was not found."
                    ));

            if (!inv.isActive()) {
                throw new ConflictException(
                        "inviteCode",
                        "INVITE_REVOKED",
                        "This invitation code has been revoked."
                );
            }

            if (inv.getExpiresAt() != null
                    && inv.getExpiresAt().toInstant().isBefore(Instant.now())) {
                throw new ConflictException(
                        "inviteCode",
                        "INVITE_EXPIRED",
                        "This invitation code has expired."
                );
            }

            if (inv.getMaxUses() != null && inv.getUsedCount() >= inv.getMaxUses()) {
                throw new ConflictException(
                        "inviteCode",
                        "INVITE_MAX_USES_REACHED",
                        "This invitation code has reached its maximum number of uses."
                );
            }

            Household household = householdDao.findByIdForUpdate(conn, inv.getHouseholdId())
                    .orElseThrow(() -> new NotFoundException(
                            "household",
                            "HOUSEHOLD_NOT_FOUND",
                            "Household not found."
                    ));

            if (!household.isActive()) {
                throw new ConflictException(
                        "household",
                        "HOUSEHOLD_ARCHIVED",
                        "This household is no longer active."
                );
            }

            int memberId;

            try {
                memberId = memberDao.insert(
                        conn,
                        household.getHouseholdId(),
                        userId,
                        HouseholdMember.ROLE_MEMBER
                );
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException(
                        "household",
                        "ALREADY_IN_HOUSEHOLD",
                        "You already belong to an active household."
                );
            }

            invitationDao.incrementUsedCount(conn, inv.getInvitationId());

            activityLogDao.insert(conn, new ActivityLog(
                    household.getHouseholdId(),
                    userId,
                    "MEMBER",
                    memberId,
                    "JOIN",
                    "Joined household via invitation code.",
                    null,
                    JsonUtil.toJson(Map.of(
                            "userId", userId,
                            "role", HouseholdMember.ROLE_MEMBER
                    ))
            ));

            conn.commit();

            return new JoinHouseholdResponse(
                    household.getHouseholdId(),
                    household.getHouseholdName(),
                    HouseholdMember.ROLE_MEMBER
            );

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

    public HouseholdResponse getHousehold(int householdId, HouseholdMember activeMember) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            Household h = householdDao.findById(conn, householdId)
                    .orElseThrow(() -> new NotFoundException(
                            "householdId",
                            "HOUSEHOLD_NOT_FOUND",
                            "Household not found."
                    ));

            int count = householdDao.countActiveMembers(conn, householdId);

            return toHouseholdResponse(h, count, activeMember.getRole());
        }
    }

    public HouseholdResponse updateHousehold(
            Connection conn,
            int householdId,
            HouseholdMember activeMember,
            UpdateHouseholdRequest request
    ) throws Exception {

        requireAdmin(activeMember);

        InputValidator.validateHouseholdInput(request.householdName, request.address);

        String name = request.householdName.trim();
        String address = InputValidator.trimOrNull(request.address);

        try {
            conn.setAutoCommit(false);

            Household existing = householdDao.findByIdForUpdate(conn, householdId)
                    .filter(Household::isActive)
                    .orElseThrow(() -> new NotFoundException(
                            "householdId",
                            "HOUSEHOLD_NOT_FOUND",
                            "Active household not found."
                    ));

            HouseholdMember verifiedAdmin = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, activeMember.getUserId())
                    .orElseThrow(() -> new ForbiddenException(
                            "NOT_HOUSEHOLD_MEMBER",
                            "You are no longer an active member of this household."
                    ));

            if (!verifiedAdmin.isAdmin()) {
                throw new ForbiddenException(
                        "ADMIN_REQUIRED",
                        "Only the household ADMIN can perform this action."
                );
            }

            Map<String, Object> beforeSnapshot = new LinkedHashMap<>();
            beforeSnapshot.put("householdName", existing.getHouseholdName());
            beforeSnapshot.put("address", existing.getAddress());

            householdDao.update(conn, householdId, name, address);

            Map<String, Object> afterSnapshot = new LinkedHashMap<>();
            afterSnapshot.put("householdName", name);
            afterSnapshot.put("address", address);

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    verifiedAdmin.getUserId(),
                    "HOUSEHOLD",
                    householdId,
                    "UPDATE",
                    "Updated household details.",
                    JsonUtil.toJson(beforeSnapshot),
                    JsonUtil.toJson(afterSnapshot)
            ));

            int memberCount = householdDao.countActiveMembers(conn, householdId);

            conn.commit();

            existing.setHouseholdName(name);
            existing.setAddress(address);

            return toHouseholdResponse(
                    existing,
                    memberCount,
                    verifiedAdmin.getRole()
            );

        } catch (Exception e) {
            DBConnection.rollbackQuietly(conn);
            throw e;
        } finally {
            DBConnection.restoreAutoCommitQuietly(conn);
        }
    }

    public List<MemberResponse> listMembers(int householdId) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            List<HouseholdMember> rows = memberDao.findByHousehold(conn, householdId);

            List<MemberResponse> result = new ArrayList<>(rows.size());

            for (HouseholdMember row : rows) {
                MemberResponse resp = toMemberResponse(row);
                if (HouseholdMember.STATUS_ACTIVE.equals(row.getStatus())) {
                    HouseholdMemberDao.MemberOutstandingSummary summary =
                            memberDao.getOutstandingSummary(conn, householdId, row.getUserId());
                    resp.userOwes = summary.userOwes();
                    resp.owedToUser = summary.owedToUser();
                    resp.netBalance = summary.netBalance();
                    resp.pendingSettlementCount = summary.pendingSettlementCount();
                    resp.isSettled = !summary.hasUnsettledObligations();
                } else {
                    java.math.BigDecimal zero = new java.math.BigDecimal("0.00");
                    resp.userOwes = zero;
                    resp.owedToUser = zero;
                    resp.netBalance = zero;
                    resp.pendingSettlementCount = 0;
                    resp.isSettled = true;
                }
                result.add(resp);
            }

            return result;
        }
    }

    public MemberResponse addMemberByEmail(
            int householdId,
            HouseholdMember actor,
            AddMemberRequest req
    ) throws SQLException {

        requireAdmin(actor);

        String email = InputValidator.validateAndNormalizeEmail(req.email);

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            householdDao.findByIdForUpdate(conn, householdId)
                    .filter(Household::isActive)
                    .orElseThrow(() -> new NotFoundException(
                            "householdId",
                            "HOUSEHOLD_NOT_FOUND",
                            "Active household not found."
                    ));

            HouseholdMember verifiedAdmin = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, actor.getUserId())
                    .orElseThrow(() -> new ForbiddenException(
                            "NOT_HOUSEHOLD_MEMBER",
                            "You are no longer an active member of this household."
                    ));

            if (!verifiedAdmin.isAdmin()) {
                throw new ForbiddenException(
                        "ADMIN_REQUIRED",
                        "Only the household ADMIN can perform this action."
                );
            }

            User user = userDao.findByEmail(conn, email)
                    .orElseThrow(() -> new NotFoundException(
                            "email",
                            "USER_NOT_FOUND",
                            "No registered account found with that email address."
                    ));

            if (!user.isActive()) {
                throw new ConflictException(
                        "email",
                        "ACCOUNT_INACTIVE",
                        "Cannot add an inactive user account."
                );
            }

            if (memberDao.findActiveByUserId(conn, user.getUserId()).isPresent()) {
                throw new ConflictException(
                        "email",
                        "ALREADY_IN_HOUSEHOLD",
                        "This user already belongs to an active household."
                );
            }

            int memberId;

            try {
                memberId = memberDao.insert(
                        conn,
                        householdId,
                        user.getUserId(),
                        HouseholdMember.ROLE_MEMBER
                );
            } catch (SQLIntegrityConstraintViolationException e) {
                throw new ConflictException(
                        "email",
                        "ALREADY_IN_HOUSEHOLD",
                        "This user already belongs to an active household."
                );
            }

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    verifiedAdmin.getUserId(),
                    "MEMBER",
                    memberId,
                    "ADD_MEMBER",
                    verifiedAdmin.getFullName() + " added " + user.getFullName() + " to the household.",
                    null,
                    JsonUtil.toJson(Map.of(
                            "userId", user.getUserId(),
                            "role", HouseholdMember.ROLE_MEMBER
                    ))
            ));

            HouseholdMember created = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, user.getUserId())
                    .orElseThrow(() -> new IllegalStateException(
                            "Inserted member could not be reloaded."
                    ));

            conn.commit();

            return toMemberResponse(created);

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

    public MemberStatusResponse removeMember(
            int householdId,
            HouseholdMember actor,
            int targetUserId
    ) throws SQLException {

        requireAdmin(actor);
        InputValidator.validatePositiveId(targetUserId, "userId");

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            householdDao.findByIdForUpdate(conn, householdId)
                    .filter(Household::isActive)
                    .orElseThrow(() -> new NotFoundException(
                            "householdId",
                            "HOUSEHOLD_NOT_FOUND",
                            "Active household not found."
                    ));

            HouseholdMember verifiedAdmin = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, actor.getUserId())
                    .orElseThrow(() -> new ForbiddenException(
                            "NOT_HOUSEHOLD_MEMBER",
                            "You are no longer an active member of this household."
                    ));

            if (!verifiedAdmin.isAdmin()) {
                throw new ForbiddenException(
                        "ADMIN_REQUIRED",
                        "Only the household ADMIN can perform this action."
                );
            }

            HouseholdMember target = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, targetUserId)
                    .orElseThrow(() -> new NotFoundException(
                            "userId",
                            "MEMBER_NOT_FOUND",
                            "Active member not found in this household."
                    ));

            if (target.isAdmin()) {
                throw new ForbiddenException(
                        "CANNOT_REMOVE_ADMIN",
                        "The active ADMIN cannot be removed. Transfer ADMIN role first."
                );
            }

            HouseholdMemberDao.MemberOutstandingSummary dues =
                    memberDao.getOutstandingSummary(conn, householdId, targetUserId);
            if (dues.hasUnsettledObligations()) {
                throw new ConflictException(
                        "member",
                        "UNSETTLED_DUES",
                        buildUnsettledMessage(target.getFullName(), "remove", dues)
                );
            }

            memberDao.markInactive(
                    conn,
                    target.getMemberId(),
                    HouseholdMember.STATUS_REMOVED
            );

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    verifiedAdmin.getUserId(),
                    "MEMBER",
                    target.getMemberId(),
                    "REMOVE_MEMBER",
                    verifiedAdmin.getFullName() + " removed " + target.getFullName() + " from the household.",
                    JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_ACTIVE)),
                    JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_REMOVED))
            ));

            conn.commit();

            return new MemberStatusResponse(
                    targetUserId,
                    HouseholdMember.STATUS_REMOVED
            );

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

    public LeaveHouseholdResponse leaveHousehold(
            int householdId,
            HouseholdMember actor
    ) throws SQLException {

        Connection conn = null;

        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            householdDao.findByIdForUpdate(conn, householdId)
                    .filter(Household::isActive)
                    .orElseThrow(() -> new NotFoundException(
                            "householdId",
                            "HOUSEHOLD_NOT_FOUND",
                            "Active household not found."
                    ));

            HouseholdMember verifiedActor = memberDao
                    .findActiveByHouseholdAndUser(conn, householdId, actor.getUserId())
                    .orElseThrow(() -> new ForbiddenException(
                            "NOT_HOUSEHOLD_MEMBER",
                            "You are no longer an active member of this household."
                    ));

            int activeCount = householdDao.countActiveMembers(conn, householdId);

            if (!verifiedActor.isAdmin()) {
                throw new ForbiddenException(
                        "ADMIN_REQUIRED",
                        "Only the household ADMIN can remove members. Ask your household Admin to remove you once your dues are cleared."
                );
            }

            if (verifiedActor.isAdmin() && activeCount > 1) {
                throw new ConflictException(
                        "role",
                        "ADMIN_TRANSFER_REQUIRED",
                        "Transfer the ADMIN role to another active member before leaving this household."
                );
            }

            HouseholdMemberDao.MemberOutstandingSummary dues =
                    memberDao.getOutstandingSummary(conn, householdId, verifiedActor.getUserId());
            if (dues.hasUnsettledObligations()) {
                throw new ConflictException(
                        "member",
                        "UNSETTLED_DUES",
                        buildUnsettledMessage("you", "leave", dues)
                );
            }

            memberDao.markInactive(
                    conn,
                    verifiedActor.getMemberId(),
                    HouseholdMember.STATUS_LEFT
            );

            activityLogDao.insert(conn, new ActivityLog(
                    householdId,
                    verifiedActor.getUserId(),
                    "MEMBER",
                    verifiedActor.getMemberId(),
                    "LEAVE",
                    verifiedActor.getFullName() + " left the household.",
                    JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_ACTIVE)),
                    JsonUtil.toJson(Map.of("status", HouseholdMember.STATUS_LEFT))
            ));

            boolean archived = false;

            if (activeCount == 1) {
                householdDao.archive(conn, householdId);

                int revokedCount = invitationDao.revokeAllActiveByHousehold(conn, householdId);

                archived = true;

                Map<String, Object> archiveDetails = new LinkedHashMap<>();
                archiveDetails.put("isActive", false);
                archiveDetails.put("revokedInvitations", revokedCount);

                activityLogDao.insert(conn, new ActivityLog(
                        householdId,
                        verifiedActor.getUserId(),
                        "HOUSEHOLD",
                        householdId,
                        "ARCHIVE_HOUSEHOLD",
                        "Archived household after sole remaining ADMIN left and revoked "
                                + revokedCount + " active invitation(s).",
                        JsonUtil.toJson(Map.of("isActive", true)),
                        JsonUtil.toJson(archiveDetails)
                ));
            }

            conn.commit();

            return new LeaveHouseholdResponse(
                    verifiedActor.getUserId(),
                    HouseholdMember.STATUS_LEFT,
                    archived
            );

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

    private void requireAdmin(HouseholdMember actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException(
                    "ADMIN_REQUIRED",
                    "Only the household ADMIN can perform this action."
            );
        }
    }

    private String buildUnsettledMessage(
            String subject,
            String actionVerb,
            HouseholdMemberDao.MemberOutstandingSummary dues) {
        List<String> reasons = new ArrayList<>();
        if (dues.userOwes().compareTo(java.math.BigDecimal.ZERO) > 0) {
            reasons.add("still owe ₹" + dues.userOwes().toPlainString());
        }
        if (dues.owedToUser().compareTo(java.math.BigDecimal.ZERO) > 0) {
            reasons.add("are owed ₹" + dues.owedToUser().toPlainString());
        }
        if (dues.pendingSettlementCount() > 0) {
            reasons.add("have " + dues.pendingSettlementCount() + " pending settlement(s)");
        } else if (dues.pendingAllocationCount() > 0) {
            reasons.add("have " + dues.pendingAllocationCount() + " pending settlement allocation(s)");
        }
        String detail = reasons.isEmpty() ? "have unsettled obligations" : String.join(" and ", reasons);
        if ("leave".equals(actionVerb)) {
            return "Cannot leave household while you " + detail + ". Settle all balances first.";
        }
        return "Cannot remove " + subject + " while they " + detail + ". All dues must be cleared before removal.";
    }

    private HouseholdResponse toHouseholdResponse(
            Household h,
            int memberCount,
            String myRole
    ) {
        HouseholdResponse r = new HouseholdResponse();
        r.householdId = h.getHouseholdId();
        r.householdName = h.getHouseholdName();
        r.address = h.getAddress();
        r.currencyCode = h.getCurrencyCode();
        r.createdBy = h.getCreatedBy();
        r.memberCount = memberCount;
        r.myRole = myRole;
        r.isActive = h.isActive();

        return r;
    }

    private MemberResponse toMemberResponse(HouseholdMember m) {
        MemberResponse r = new MemberResponse();
        r.memberId = m.getMemberId();
        r.userId = m.getUserId();
        r.fullName = m.getFullName();
        r.email = m.getEmail();
        r.upiId = m.getUpiId();
        r.role = m.getRole();
        r.status = m.getStatus();
        r.joinedAt = m.getJoinedAt();
        r.leftAt = m.getLeftAt();

        return r;
    }
}
