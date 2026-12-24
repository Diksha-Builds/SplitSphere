/* ============================================================================
 * SplitSphere — Mock API Skeleton (Phase 0)
 * Defines method signatures aligned with docs/api-contract.md v2.0.
 * Module logic and sample state will be populated across Phases 1–4.
 * ============================================================================ */

window.SplitSphereMockApi = (function () {
    function notImplemented(methodName) {
        return Promise.resolve({
            success: false,
            message: `[Phase 0 Skeleton] ${methodName} is not implemented yet.`,
            data: null,
            errors: []
        });
    }

    return Object.freeze({
        // Auth
        register: () => notImplemented('POST /auth/register'),
        login: () => notImplemented('POST /auth/login'),
        logout: () => notImplemented('POST /auth/logout'),
        me: () => notImplemented('GET /auth/me'),

        // M1 — Household Management, Invitations & Admin Transfer
        createHousehold: () => notImplemented('POST /households'),
        joinHousehold: () => notImplemented('POST /households/join'),
        getHousehold: () => notImplemented('GET /households/{householdId}'),
        updateHousehold: () => notImplemented('PUT /households/{householdId}'),
        listMembers: () => notImplemented('GET /households/{householdId}/members'),
        addMember: () => notImplemented('POST /households/{householdId}/members'),
        removeMember: () => notImplemented('DELETE /households/{householdId}/members/{userId}'),
        transferAdmin: () => notImplemented('POST /households/{householdId}/transfer-admin'),
        leaveHousehold: () => notImplemented('POST /households/{householdId}/leave'),
        createInvitation: () => notImplemented('POST /households/{householdId}/invitations'),
        listInvitations: () => notImplemented('GET /households/{householdId}/invitations'),
        revokeInvitation: () => notImplemented('PATCH /households/{householdId}/invitations/{invitationId}/revoke'),

        // M2 & M3 — Expenses, Standard & Fairness Splits, Adjustments
        listFairnessCriteria: () => notImplemented('GET /households/{householdId}/fairness-criteria'),
        createFairnessCriterion: () => notImplemented('POST /households/{householdId}/fairness-criteria'),
        previewSplit: () => notImplemented('POST /households/{householdId}/expenses/preview-split'),
        createExpense: () => notImplemented('POST /households/{householdId}/expenses'),
        createFairnessExpense: () => notImplemented('POST /households/{householdId}/expenses/fairness'),
        listExpenses: () => notImplemented('GET /households/{householdId}/expenses'),
        getExpense: () => notImplemented('GET /households/{householdId}/expenses/{expenseId}'),
        updateExpense: () => notImplemented('PUT /households/{householdId}/expenses/{expenseId}'),
        deleteExpense: () => notImplemented('DELETE /households/{householdId}/expenses/{expenseId}'),
        createAdjustment: () => notImplemented('POST /households/{householdId}/expenses/{expenseId}/adjustments'),

        // M4 — Obligations, Settlements & Split Allocations
        getObligations: () => notImplemented('GET /households/{householdId}/obligations'),
        listSettlements: () => notImplemented('GET /households/{householdId}/settlements'),
        getSettlement: () => notImplemented('GET /households/{householdId}/settlements/{settlementId}'),
        createSettlement: () => notImplemented('POST /households/{householdId}/settlements'),
        cancelSettlement: () => notImplemented('POST /households/{householdId}/settlements/{settlementId}/cancel'),
        verifySettlement: () => notImplemented('POST /households/{householdId}/settlements/{settlementId}/verify'),
        rejectSettlement: () => notImplemented('POST /households/{householdId}/settlements/{settlementId}/reject'),

        // M5 — Transaction Optimization
        getOptimization: () => notImplemented('GET /households/{householdId}/optimization'),

        // M6 — Payment Proofs
        uploadProof: () => notImplemented('POST /settlements/{settlementId}/proofs'),
        listProofs: () => notImplemented('GET /settlements/{settlementId}/proofs'),

        // M7 — Monthly Budgets & Charts
        upsertBudget: () => notImplemented('PUT /households/{householdId}/budgets/{year}/{month}'),
        getBudget: () => notImplemented('GET /households/{householdId}/budgets/{year}/{month}'),
        getBudgetCharts: () => notImplemented('GET /households/{householdId}/budgets/{year}/{month}/charts'),

        // M8 — Notifications
        listNotifications: () => notImplemented('GET /notifications'),
        getUnreadCount: () => notImplemented('GET /notifications/unread-count'),
        markNotificationRead: () => notImplemented('PATCH /notifications/{notificationId}/read'),
        markAllNotificationsRead: () => notImplemented('PATCH /notifications/read-all'),

        // M9 — History
        getHistory: () => notImplemented('GET /households/{householdId}/history')
    });
})();
