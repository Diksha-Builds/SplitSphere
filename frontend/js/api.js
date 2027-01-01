/* ============================================================================
 * SplitSphere — API Client (Contract v2.0)
 * Dispatches to SplitSphereMockApi when USE_MOCK is true, or same-origin
 * fetch() with AbortController timeout when false.
 * Response envelope: { success, message, data, errors }
 * ============================================================================ */

window.SplitSphereApi = (function () {
    const config = window.SPLITSPHERE_CONFIG;
    const mock = window.SplitSphereMockApi;

    function qs(params) {
        if (!params) return '';
        const sp = new URLSearchParams();
        Object.entries(params).forEach(([k, v]) => {
            if (v !== undefined && v !== null && v !== '') {
                sp.append(k, String(v));
            }
        });
        const str = sp.toString();
        return str ? `?${str}` : '';
    }

    async function request(path, options = {}) {
        const controller = new AbortController();
        const timer = window.setTimeout(() => controller.abort(), config.REQUEST_TIMEOUT_MS || 15000);
        try {
            const isFormData = options.body instanceof FormData;
            const headers = { ...(options.headers || {}) };
            if (!isFormData && options.body && !headers['Content-Type']) {
                headers['Content-Type'] = 'application/json';
            }

            const response = await fetch(`${config.API_BASE_URL}${path}`, {
                credentials: config.IS_CROSS_ORIGIN ? 'include' : 'same-origin',
                signal: controller.signal,
                ...options,
                headers
            });

            const contentType = response.headers.get('Content-Type') || '';
            const payload = contentType.includes('application/json')
                ? await response.json()
                : null;

            if (!response.ok) {
                const err = new Error((payload && payload.message) || `Request failed (${response.status})`);
                err.status = response.status;
                err.errors = (payload && payload.errors) || [];
                throw err;
            }
            return payload;
        } catch (err) {
            if (err && err.name === 'AbortError') {
                const timeoutErr = new Error('Request timed out. Please try again.');
                timeoutErr.status = 408;
                timeoutErr.errors = [];
                throw timeoutErr;
            }
            throw err;
        } finally {
            window.clearTimeout(timer);
        }
    }

    async function callMock(fnName, ...args) {
        if (!mock || typeof mock[fnName] !== 'function') {
            throw new Error(`Mock method "${fnName}" is not implemented.`);
        }
        const res = await mock[fnName](...args);
        if (!res || res.success === false) {
            const err = new Error((res && res.message) || 'Action failed.');
            err.status = (res && res.status) || 400;
            err.errors = (res && res.errors) || [];
            throw err;
        }
        return res;
    }

    const useMock = () => Boolean(config.USE_MOCK);

    return Object.freeze({
        request,

        // Auth
        register: (body) => useMock()
            ? callMock('register', body)
            : request('/auth/register', { method: 'POST', body: JSON.stringify(body) }),
        login: (body) => useMock()
            ? callMock('login', body)
            : request('/auth/login', { method: 'POST', body: JSON.stringify(body) }),
        logout: () => useMock()
            ? callMock('logout')
            : request('/auth/logout', { method: 'POST' }),
        verifyEmail: (body) => request('/auth/verify-email', { method: 'POST', body: JSON.stringify(body) }),
        resendOtp: (body) => request('/auth/resend-otp', { method: 'POST', body: JSON.stringify(body) }),
        deleteAccount: (body) => request('/auth/delete-account', { method: 'POST', body: JSON.stringify(body) }),
        me: () => useMock()
            ? callMock('me')
            : request('/auth/me'),

        // M1 — Household Management
        createHousehold: (body) => useMock()
            ? callMock('createHousehold', body)
            : request('/households', { method: 'POST', body: JSON.stringify(body) }),
        joinHousehold: (body) => useMock()
            ? callMock('joinHousehold', body)
            : request('/households/join', { method: 'POST', body: JSON.stringify(body) }),
        getHousehold: (householdId) => useMock()
            ? callMock('getHousehold', householdId)
            : request(`/households/${householdId}`),
        updateHousehold: (householdId, body) => useMock()
            ? callMock('updateHousehold', householdId, body)
            : request(`/households/${householdId}`, { method: 'PUT', body: JSON.stringify(body) }),
        listMembers: (householdId, params) => useMock()
            ? callMock('listMembers', householdId, params)
            : request(`/households/${householdId}/members${qs(params)}`),
        addMember: (householdId, body) => useMock()
            ? callMock('addMember', householdId, body)
            : request(`/households/${householdId}/members`, { method: 'POST', body: JSON.stringify(body) }),
        removeMember: (householdId, userId) => useMock()
            ? callMock('removeMember', householdId, userId)
            : request(`/households/${householdId}/members/${userId}`, { method: 'DELETE' }),
        transferAdmin: (householdId, body) => useMock()
            ? callMock('transferAdmin', householdId, body)
            : request(`/households/${householdId}/transfer-admin`, { method: 'POST', body: JSON.stringify(body) }),
        leaveHousehold: (householdId) => useMock()
            ? callMock('leaveHousehold', householdId)
            : request(`/households/${householdId}/leave`, { method: 'POST' }),
        createInvitation: (householdId, body) => useMock()
            ? callMock('createInvitation', householdId, body)
            : request(`/households/${householdId}/invitations`, { method: 'POST', body: JSON.stringify(body || {}) }),
        listInvitations: (householdId) => useMock()
            ? callMock('listInvitations', householdId)
            : request(`/households/${householdId}/invitations`),
        revokeInvitation: (householdId, invitationId) => useMock()
            ? callMock('revokeInvitation', householdId, invitationId)
            : request(`/households/${householdId}/invitations/${invitationId}/revoke`, { method: 'PATCH' }),

        // M2 & M3 — Expenses, Splits & Adjustments
        listFairnessCriteria: (householdId) => useMock()
            ? callMock('listFairnessCriteria', householdId)
            : request(`/households/${householdId}/fairness-criteria`),
        createFairnessCriterion: (householdId, body) => useMock()
            ? callMock('createFairnessCriterion', householdId, body)
            : request(`/households/${householdId}/fairness-criteria`, { method: 'POST', body: JSON.stringify(body) }),
        previewSplit: (householdId, body) => useMock()
            ? callMock('previewSplit', householdId, body)
            : request(`/households/${householdId}/expenses/preview-split`, { method: 'POST', body: JSON.stringify(body) }),
        createExpense: (householdId, body) => useMock()
            ? callMock('createExpense', householdId, body)
            : request(`/households/${householdId}/expenses`, { method: 'POST', body: JSON.stringify(body) }),
        createFairnessExpense: (householdId, body) => useMock()
            ? callMock('createFairnessExpense', householdId, body)
            : request(`/households/${householdId}/expenses/fairness`, { method: 'POST', body: JSON.stringify(body) }),
        listExpenses: (householdId, params) => useMock()
            ? callMock('listExpenses', householdId, params)
            : request(`/households/${householdId}/expenses${qs(params)}`),
        getExpense: (householdId, expenseId) => useMock()
            ? callMock('getExpense', householdId, expenseId)
            : request(`/households/${householdId}/expenses/${expenseId}`),
        updateExpense: (householdId, expenseId, body) => useMock()
            ? callMock('updateExpense', householdId, expenseId, body)
            : request(`/households/${householdId}/expenses/${expenseId}`, { method: 'PUT', body: JSON.stringify(body) }),
        deleteExpense: (householdId, expenseId) => useMock()
            ? callMock('deleteExpense', householdId, expenseId)
            : request(`/households/${householdId}/expenses/${expenseId}`, { method: 'DELETE' }),
        createAdjustment: (householdId, expenseId, body) => useMock()
            ? callMock('createAdjustment', householdId, expenseId, body)
            : request(`/households/${householdId}/expenses/${expenseId}/adjustments`, { method: 'POST', body: JSON.stringify(body) }),

        // M4 — Obligations & Settlements
        getObligations: (householdId) => useMock()
            ? callMock('getObligations', householdId)
            : request(`/households/${householdId}/obligations`),
        listSettlements: (householdId, params) => useMock()
            ? callMock('listSettlements', householdId, params)
            : request(`/households/${householdId}/settlements${qs(params)}`),
        getSettlement: (householdId, settlementId) => useMock()
            ? callMock('getSettlement', householdId, settlementId)
            : request(`/households/${householdId}/settlements/${settlementId}`),
        createSettlement: (householdId, body) => useMock()
            ? callMock('createSettlement', householdId, body)
            : request(`/households/${householdId}/settlements`, { method: 'POST', body: JSON.stringify(body) }),
        cancelSettlement: (householdId, settlementId) => useMock()
            ? callMock('cancelSettlement', householdId, settlementId)
            : request(`/households/${householdId}/settlements/${settlementId}/cancel`, { method: 'POST' }),
        verifySettlement: (householdId, settlementId) => useMock()
            ? callMock('verifySettlement', householdId, settlementId)
            : request(`/households/${householdId}/settlements/${settlementId}/verify`, { method: 'POST' }),
        rejectSettlement: (householdId, settlementId, body) => useMock()
            ? callMock('rejectSettlement', householdId, settlementId, body)
            : request(`/households/${householdId}/settlements/${settlementId}/reject`, { method: 'POST', body: JSON.stringify(body) }),

        // M5 — Optimization
        getOptimization: (householdId) => useMock()
            ? callMock('getOptimization', householdId)
            : request(`/households/${householdId}/optimization`),

        // M6 — Proofs
        uploadProof: (settlementId, file) => {
            if (useMock()) return callMock('uploadProof', settlementId, file);
            const fd = new FormData();
            fd.append('proofFile', file);
            return request(`/settlements/${settlementId}/proofs`, { method: 'POST', body: fd });
        },
        listProofs: (settlementId) => useMock()
            ? callMock('listProofs', settlementId)
            : request(`/settlements/${settlementId}/proofs`),
        proofFileUrl: (proofId, download = false) =>
            `${config.API_BASE_URL}/proofs/${proofId}/file${download ? '?download=true' : ''}`,

        // M7 — Budgets & Charts
        upsertBudget: (householdId, year, month, body) => useMock()
            ? callMock('upsertBudget', householdId, year, month, body)
            : request(`/households/${householdId}/budgets/${year}/${month}`, { method: 'PUT', body: JSON.stringify(body) }),
        getBudget: (householdId, year, month) => useMock()
            ? callMock('getBudget', householdId, year, month)
            : request(`/households/${householdId}/budgets/${year}/${month}`),
        getBudgetCharts: (householdId, year, month) => useMock()
            ? callMock('getBudgetCharts', householdId, year, month)
            : request(`/households/${householdId}/budgets/${year}/${month}/charts`),

        // M8 — Notifications
        listNotifications: (params) => useMock()
            ? callMock('listNotifications', params)
            : request(`/notifications${qs(params)}`),
        getUnreadCount: () => useMock()
            ? callMock('getUnreadCount')
            : request('/notifications/unread-count'),
        markNotificationRead: (notificationId) => useMock()
            ? callMock('markNotificationRead', notificationId)
            : request(`/notifications/${notificationId}/read`, { method: 'PATCH' }),
        markAllNotificationsRead: () => useMock()
            ? callMock('markAllNotificationsRead')
            : request('/notifications/read-all', { method: 'PATCH' }),

        // M9 — History
        getHistory: (householdId, params) => useMock()
            ? callMock('getHistory', householdId, params)
            : request(`/households/${householdId}/history${qs(params)}`),

        // Account Profile & Notification Preferences (Real backend endpoints!)
        isMock: useMock,
        updateProfile: (body) => useMock()
            ? callMock('updateProfileMockOnly', body)
            : request('/auth/me', { method: 'PUT', body: JSON.stringify(body) }),
        getPreferences: () => useMock()
            ? callMock('getPreferencesMockOnly')
            : request('/auth/preferences'),
        updatePreferences: (body) => useMock()
            ? callMock('updatePreferencesMockOnly', body)
            : request('/auth/preferences', { method: 'PUT', body: JSON.stringify(body) }),
        resetDemoDataMockOnly: () => useMock()
            ? callMock('resetDemoDataMockOnly')
            : Promise.reject(new Error('Reset demo data is mock-only.'))
    });
})();
