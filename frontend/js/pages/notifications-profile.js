/* ============================================================================
 * SplitSphere — Notifications & Profile Page Controller
 * Note: Profile update and notification preferences are mock-only
 * (no corresponding endpoints exist in docs/api-contract.md v2.0).
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const layout = window.SplitSphereLayout;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    document.getElementById('np-logout-btn').innerHTML = `${icons.get('logout')} <span>Log out</span>`;
    document.getElementById('save-profile-btn').innerHTML = `${icons.get('check')} <span>Save profile</span>`;
    if (api.isMock()) document.getElementById('demo-reset-card').classList.remove('hidden');

    const ctx = await layout.init({ activePage: 'notifications-profile', breadcrumb: 'Notifications & profile', showMonthSwitcher: false });
    if (!ctx) return;

    const { session, household } = ctx;
    let unreadOnly = false;
    let prefs = { expenseUpdates: true, settlementReminders: true, budgetAlerts: true };

    document.getElementById('np-subtitle').textContent = `Manage your personal details and stay up to date with ${household.householdName}.`;
    document.getElementById('notif-subtitle').textContent = `Recent activity in ${household.householdName}`;

    function fillProfile(user) {
        document.getElementById('profile-avatar').innerHTML = fmt.avatarHtml(user.userId, user.fullName, 'avatar-xl');
        document.getElementById('profile-display-name').textContent = fmt.firstName(user.fullName);
        document.getElementById('profile-display-meta').textContent = `${household.householdName} · ${household.myRole === 'ADMIN' ? 'Admin' : 'Member'}`;
        document.getElementById('prof-name').value = user.fullName || '';
        document.getElementById('prof-email').value = user.email || '';
        document.getElementById('prof-phone').value = user.phone || '';
    }

    function notifIcon(type) {
        const meta = c.NOTIFICATION_TYPES.find((t) => t.code === type);
        return meta ? meta.icon : 'bell';
    }

    async function loadNotifications() {
        try {
            const [listRes, countRes] = await Promise.all([
                api.listNotifications({ unreadOnly: unreadOnly ? 'true' : '' }),
                api.getUnreadCount()
            ]);
            const items = (listRes.data && listRes.data.items) || [];
            const unread = (countRes.data && countRes.data.unreadCount) || 0;

            document.getElementById('notif-unread-pill').textContent = `${unread} unread`;
            document.getElementById('mark-all-read-btn').disabled = unread === 0;
            layout.refreshUnreadBadge();

            const listEl = document.getElementById('notif-list');
            if (!items.length) {
                listEl.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('bell')}</span><div class="font-semibold">${unreadOnly ? 'No unread notifications' : 'No notifications yet'}</div><p class="text-xs text-subtle">You're all caught up!</p></div>`;
                return;
            }

            listEl.innerHTML = items.map((n) => `
                <div class="notif-item" data-notif-id="${n.notificationId}" data-read="${n.isRead}">
                    <span class="icon-tile icon-tile-sm ${n.isRead ? '' : 'icon-tile-white'}" style="${n.isRead ? 'background:var(--lav-50);' : 'background:var(--lav-100);'}">
                        ${icons.get(notifIcon(n.type))}
                    </span>
                    <div class="flex-1 min-w-0">
                        <div class="text-sm ${n.isRead ? 'font-semibold text-muted' : 'font-bold'}">${fmt.escapeHtml(n.title)}</div>
                        <div class="text-xs text-muted mt-1">${fmt.escapeHtml(n.message)}</div>
                        <div class="text-xs text-subtle mt-1">${fmt.dateTime(n.createdAt)}</div>
                    </div>
                    ${n.isRead ? '' : '<span class="notif-unread-dot" title="Unread"></span>'}
                </div>
            `).join('');

            listEl.querySelectorAll('.notif-item').forEach((row) => {
                row.addEventListener('click', async () => {
                    if (row.dataset.read === 'true') return;
                    try {
                        await api.markNotificationRead(Number(row.dataset.notifId));
                        await loadNotifications();
                    } catch (err) {
                        toast.error(err.message);
                    }
                });
            });
        } catch (err) {
            toast.error(err.message);
        }
    }

    function renderPrefs() {
        const rows = [
            { key: 'expenseUpdates', label: 'Expense updates' },
            { key: 'settlementReminders', label: 'Settlement reminders' },
            { key: 'budgetAlerts', label: 'Budget alerts' }
        ];
        document.getElementById('prefs-list').innerHTML = rows.map((r) => `
            <div class="toggle-row">
                <span class="text-sm font-semibold">${fmt.escapeHtml(r.label)}</span>
                <button type="button" class="toggle-btn ${prefs[r.key] ? 'is-on' : ''}" data-pref-key="${r.key}" aria-pressed="${prefs[r.key]}">
                    ${prefs[r.key] ? 'On' : 'Off'}
                </button>
            </div>
        `).join('');

        document.querySelectorAll('[data-pref-key]').forEach((btn) => {
            btn.addEventListener('click', async () => {
                const key = btn.dataset.prefKey;
                const next = { ...prefs, [key]: !prefs[key] };
                try {
                    const res = await api.updatePreferencesMockOnly(next);
                    prefs = res.data;
                    renderPrefs();
                    toast.success('Preference saved (mock-only).');
                } catch (err) {
                    toast.info(err.message);
                }
            });
        });
    }

    document.getElementById('mark-all-read-btn').addEventListener('click', async () => {
        try {
            await api.markAllNotificationsRead();
            toast.success('All notifications marked as read.');
            await loadNotifications();
        } catch (err) {
            toast.error(err.message);
        }
    });

    document.querySelectorAll('#notif-filter-tabs .tab-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('#notif-filter-tabs .tab-btn').forEach((b) => b.classList.remove('is-active'));
            btn.classList.add('is-active');
            unreadOnly = btn.dataset.unread === 'true';
            loadNotifications();
        });
    });

    document.getElementById('profile-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const alertEl = document.getElementById('profile-alert');
        alertEl.innerHTML = '';
        const fullName = document.getElementById('prof-name').value.trim();
        const email = document.getElementById('prof-email').value.trim();
        const phone = document.getElementById('prof-phone').value.trim();
        if (fullName.length < 2 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Enter a valid name and email address.</span></div>`;
            return;
        }
        try {
            const res = await api.updateProfileMockOnly({ fullName, email, phone });
            fillProfile(res.data);
            layout.updateUserName(res.data.fullName);
            toast.success('Profile updated locally (mock-only).');
        } catch (err) {
            alertEl.innerHTML = `<div class="alert alert-warning">${icons.get('info')}<span>${fmt.escapeHtml(err.message)}</span></div>`;
        }
    });

    document.getElementById('np-logout-btn').addEventListener('click', async () => {
        await api.logout();
        window.location.href = 'login.html';
    });

    const resetBtn = document.getElementById('reset-demo-btn');
    if (resetBtn) {
        resetBtn.addEventListener('click', async () => {
            const okC = await modal.confirm({
                title: 'Reset demo data?',
                message: 'All local changes will be replaced with the fresh Green Nest December 2026 seed data.',
                confirmText: 'Reset data',
                danger: true
            });
            if (!okC) return;
            await api.resetDemoDataMockOnly();
            toast.success('Demo data reset!');
            window.location.href = 'dashboard.html';
        });
    }

    fillProfile(session);
    if (api.isMock()) {
        try {
            const pr = await api.getPreferencesMockOnly();
            prefs = pr.data;
        } catch (_e) {
            // keep defaults
        }
    }
    renderPrefs();
    await loadNotifications();
})();
