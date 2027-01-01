/* ============================================================================
 * SplitSphere — Notifications & Profile Page Controller
 * Profile updates and notification preferences are persisted to MySQL via
 * PUT /api/v1/auth/me and GET/PUT /api/v1/auth/preferences.
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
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

    // Theme button inside settings card synced with topbar toggle
    const themeBtn = document.getElementById('settings-theme-btn');
    if (themeBtn) {
        const syncThemeBtn = () => {
            const isDark = storage.getTheme() === 'dark';
            themeBtn.textContent = isDark ? 'Dark' : 'Light';
            themeBtn.classList.toggle('is-on', isDark);
        };
        syncThemeBtn();
        themeBtn.addEventListener('click', () => {
            storage.toggleTheme();
            syncThemeBtn();
        });
        window.addEventListener('ss-theme-change', syncThemeBtn);
    }

    function fillProfile(user) {
        document.getElementById('profile-avatar').innerHTML = fmt.avatarHtml(user.userId, user.fullName, 'avatar-xl');
        document.getElementById('profile-display-name').textContent = user.fullName;
        document.getElementById('profile-display-meta').textContent = `${household.householdName} · ${household.myRole === 'ADMIN' ? 'Admin' : 'Member'}`;
        document.getElementById('prof-name').value = user.fullName || '';
        document.getElementById('prof-email').value = user.email || '';
        document.getElementById('prof-phone').value = user.phone || '';
        document.getElementById('prof-upi').value = user.upiId || '';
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
                    <span class="icon-tile icon-tile-sm ${n.isRead ? '' : 'icon-tile-white'}" style="${n.isRead ? 'background:var(--color-surface-muted);' : 'background:var(--lav-100);'}">
                        ${icons.get(notifIcon(n.notificationType || n.type))}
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
                        toast.error(fmt.formatErrorSummary(err));
                    }
                });
            });
        } catch (err) {
            toast.error(fmt.formatErrorSummary(err));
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
                btn.disabled = true;
                try {
                    const res = await api.updatePreferences(next);
                    prefs = res.data;
                    renderPrefs();
                    toast.success('Notification preference saved.');
                } catch (err) {
                    toast.error(fmt.formatErrorSummary(err));
                    btn.disabled = false;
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
            toast.error(fmt.formatErrorSummary(err));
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

    const profileForm = document.getElementById('profile-form');
    profileForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        const alertEl = document.getElementById('profile-alert');
        alertEl.innerHTML = '';
        fmt.clearFieldErrors(profileForm, ['err-prof-name', 'err-prof-email', 'err-prof-phone', 'err-prof-upi']);

        const fullName = document.getElementById('prof-name').value.trim();
        const email = document.getElementById('prof-email').value.trim();
        const phone = document.getElementById('prof-phone').value.trim();
        const upiId = document.getElementById('prof-upi').value.trim();
        if (fullName.length < 2) {
            document.getElementById('err-prof-name').textContent = 'Full name must be at least 2 characters.';
            document.getElementById('prof-name').classList.add('is-invalid');
            return;
        }
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            document.getElementById('err-prof-email').textContent = 'Please enter a valid email address.';
            document.getElementById('prof-email').classList.add('is-invalid');
            return;
        }
        if (!upiId) {
            document.getElementById('err-prof-upi').textContent = 'UPI ID is required (for example: name@okaxis).';
            document.getElementById('prof-upi').classList.add('is-invalid');
            return;
        }
        if (!/^[A-Za-z0-9._\-]{2,64}@[A-Za-z]{2,35}$/.test(upiId)) {
            document.getElementById('err-prof-upi').textContent = 'Please enter a valid UPI ID (for example: name@okaxis).';
            document.getElementById('prof-upi').classList.add('is-invalid');
            return;
        }
        const saveBtn = document.getElementById('save-profile-btn');
        saveBtn.disabled = true;
        try {
            const res = await api.updateProfile({ fullName, email, phone: phone || undefined, upiId });
            fillProfile(res.data);
            layout.updateUserName(res.data.fullName);
            const upiBanner = document.getElementById('upi-missing-banner');
            if (upiBanner && res.data && res.data.upiId) upiBanner.remove();
            toast.success('Profile saved successfully.');
        } catch (err) {
            const mapped = fmt.applyFieldErrors(profileForm, err, {
                fullName: { inputId: 'prof-name', errorId: 'err-prof-name' },
                email: { inputId: 'prof-email', errorId: 'err-prof-email' },
                phone: { inputId: 'prof-phone', errorId: 'err-prof-phone' },
                upiId: { inputId: 'prof-upi', errorId: 'err-prof-upi' }
            });
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(mapped ? (err.message || 'Please fix the highlighted fields.') : fmt.formatErrorSummary(err))}</span></div>`;
        } finally {
            saveBtn.disabled = false;
        }
    });

    const deleteAccountBtn = document.getElementById('open-delete-account-btn');
    if (deleteAccountBtn) {
        deleteAccountBtn.addEventListener('click', () => {
            const handle = modal.open({
                title: 'Delete your account?',
                subtitle: 'This action cannot be undone.',
                size: 'sm',
                bodyHtml: `
                    <form id="delete-account-form" class="flex flex-col gap-4" novalidate>
                        <div class="alert alert-danger">
                            ${icons.get('alert')}
                            <span>Your account will be deactivated, your phone and UPI ID removed, all memberships ended, and all active sessions signed out. Past expenses and payments keep your name marked <strong>(deleted account)</strong>.</span>
                        </div>
                        <div id="delete-account-alert"></div>
                        <div class="form-group">
                            <label class="form-label" for="del-password">Current password</label>
                            <input class="form-control" id="del-password" type="password" autocomplete="current-password" placeholder="Enter your current password" required>
                            <div class="form-error" id="err-del-password"></div>
                        </div>
                        <label class="form-checkbox">
                            <input type="checkbox" id="del-confirm-check">
                            <span>I understand this will permanently deactivate my account.</span>
                        </label>
                        <div class="form-error" id="err-del-confirm"></div>
                    </form>
                `,
                footerHtml: `
                    <button type="button" class="btn btn-secondary" id="del-cancel-btn">Cancel</button>
                    <button type="button" class="btn btn-danger" id="del-submit-btn">Delete account</button>
                `
            });

            const formEl = handle.el.querySelector('#delete-account-form');
            const alertEl = handle.el.querySelector('#delete-account-alert');
            const pwEl = handle.el.querySelector('#del-password');
            const checkEl = handle.el.querySelector('#del-confirm-check');
            const errPw = handle.el.querySelector('#err-del-password');
            const errCheck = handle.el.querySelector('#err-del-confirm');
            const submitBtn = handle.el.querySelector('#del-submit-btn');

            handle.el.querySelector('#del-cancel-btn').addEventListener('click', () => handle.close());
            submitBtn.addEventListener('click', async () => {
                alertEl.innerHTML = '';
                errPw.textContent = '';
                errCheck.textContent = '';
                pwEl.classList.remove('is-invalid');

                const password = pwEl.value;
                const confirmed = checkEl.checked;
                let valid = true;
                if (!password) {
                    errPw.textContent = 'Enter your current password.';
                    pwEl.classList.add('is-invalid');
                    valid = false;
                }
                if (!confirmed) {
                    errCheck.textContent = 'Please check the box to confirm account deletion.';
                    valid = false;
                }
                if (!valid) return;

                submitBtn.disabled = true;
                submitBtn.textContent = 'Deleting…';
                try {
                    await api.deleteAccount({ password, confirmed: true });
                    storage.setRememberedUser(null);
                    handle.close();
                    toast.success('Your account has been deleted.');
                    window.location.href = 'login.html?deleted=1';
                } catch (err) {
                    const mapped = fmt.applyFieldErrors(formEl, err, {
                        password: { inputId: 'del-password', errorId: 'err-del-password' },
                        confirmed: { errorId: 'err-del-confirm' }
                    });
                    alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(mapped ? (err.message || 'Could not delete account.') : fmt.formatErrorSummary(err))}</span></div>`;
                    submitBtn.disabled = false;
                    submitBtn.textContent = 'Delete account';
                }
            });
        });
    }

    document.getElementById('np-logout-btn').addEventListener('click', async () => {
        await api.logout();
        window.location.href = 'login.html';
    });

    const resetBtn = document.getElementById('reset-demo-btn');
    if (resetBtn) {
        resetBtn.addEventListener('click', async () => {
            const okC = await modal.confirm({
                title: 'Reset demo data?',
                message: 'All local changes will be replaced with the fresh Green Nest December 2026 sample data.',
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
    const pastHouseholds = Array.isArray(session.pastHouseholds) ? session.pastHouseholds : [];
    const pastCard = document.getElementById('np-past-households-card');
    const pastList = document.getElementById('np-past-households-list');
    if (pastCard && pastList && pastHouseholds.length) {
        pastCard.classList.remove('hidden');
        pastList.innerHTML = pastHouseholds.map((ph) => `
            <div class="stack-item">
                <div class="min-w-0">
                    <div class="text-sm font-bold truncate">${fmt.escapeHtml(ph.householdName)}</div>
                    <div class="text-xs text-subtle">${fmt.escapeHtml(ph.status)}${ph.leftAt ? ` · Ended ${fmt.fullDate(ph.leftAt)}` : ''}</div>
                </div>
                <a class="btn btn-sm btn-secondary" href="history.html?householdId=${ph.householdId}&readonly=1">View history</a>
            </div>
        `).join('');
    }
    try {
        const pr = await api.getPreferences();
        if (pr && pr.data) prefs = pr.data;
    } catch (_e) {
        // keep defaults cleanly if user_preferences table not yet migrated
    }
    renderPrefs();
    await loadNotifications();
})();
