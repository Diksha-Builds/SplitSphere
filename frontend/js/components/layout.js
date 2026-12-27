/* ============================================================================
 * SplitSphere — Shared App Shell & Auth Guard
 * Renders sidebar, topbar, breadcrumb, month switcher, unread notification
 * badge, user menu, and responsive drawer.
 * ============================================================================ */

window.SplitSphereLayout = (function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;

    let currentSession = null;
    let periodChangeListeners = [];

    function onPeriodChange(fn) {
        if (typeof fn === 'function') periodChangeListeners.push(fn);
    }

    function getSession() {
        return currentSession;
    }

    async function refreshUnreadBadge() {
        try {
            const res = await api.getUnreadCount();
            const count = (res.data && res.data.unreadCount) || 0;
            const topBadge = document.getElementById('topbar-unread-badge');
            const navBadge = document.getElementById('nav-unread-badge');
            if (topBadge) {
                topBadge.textContent = count > 99 ? '99+' : String(count);
                topBadge.classList.toggle('hidden', count === 0);
            }
            if (navBadge) {
                navBadge.textContent = count > 99 ? '99+' : String(count);
                navBadge.classList.toggle('hidden', count === 0);
            }
        } catch (_err) {
            // ignore silently
        }
    }

    function renderMonthLabel() {
        const el = document.getElementById('month-switcher-label');
        if (!el) return;
        const p = storage.getPeriod();
        el.textContent = fmt.monthLabel(p.year, p.month);
    }

    async function init({ activePage, breadcrumb, showMonthSwitcher = true }) {
        try {
            const meRes = await api.me();
            currentSession = meRes.data;
        } catch (_err) {
            window.location.href = 'login.html';
            return null;
        }

        if (!currentSession.activeHousehold) {
            window.location.href = 'onboarding.html';
            return null;
        }

        let hh = null;
        try {
            const hhRes = await api.getHousehold(currentSession.activeHousehold.householdId);
            hh = hhRes.data;
        } catch (_err) {
            hh = {
                householdId: currentSession.activeHousehold.householdId,
                householdName: currentSession.activeHousehold.householdName,
                memberCount: 1,
                myRole: currentSession.activeHousehold.role
            };
        }

        const shell = document.getElementById('app-shell');
        const mainContent = document.getElementById('page-content');
        if (!shell || !mainContent) return currentSession;

        const period = storage.getPeriod();
        const roleLabel = hh.myRole === 'ADMIN' ? 'Admin' : 'Member';

        const navHtml = c.NAV_ITEMS.map((item) => {
            const isActive = item.id === activePage;
            const badgeHtml = item.id === 'notifications-profile'
                ? '<span id="nav-unread-badge" class="nav-pill hidden">0</span>'
                : '';
            return `
                <a href="${item.href}" class="nav-item ${isActive ? 'is-active' : ''}">
                    ${icons.get(item.icon)}
                    <span class="truncate">${fmt.escapeHtml(item.label)}</span>
                    ${badgeHtml}
                </a>
            `;
        }).join('');

        const sidebarHtml = `
            <div class="sidebar-backdrop" id="sidebar-backdrop"></div>
            <aside class="sidebar" id="app-sidebar" aria-label="Primary navigation">
                <a href="dashboard.html" class="brand-mark">
                    <span class="brand-logo">${icons.get('logo')}</span>
                    <span>SplitSphere</span>
                </a>

                <a href="household.html" class="sidebar-household">
                    <span class="icon-tile icon-tile-sm">${icons.get('home')}</span>
                    <div class="flex-1 truncate">
                        <div class="sidebar-household-name truncate" id="sidebar-hh-name">${fmt.escapeHtml(hh.householdName)}</div>
                        <div class="sidebar-household-meta" id="sidebar-hh-count">${hh.memberCount} ${hh.memberCount === 1 ? 'flatmate' : 'flatmates'}</div>
                    </div>
                </a>

                <div class="flex-1 flex flex-col">
                    <div class="sidebar-section-label">Workspace</div>
                    <nav class="sidebar-nav">
                        ${navHtml}
                    </nav>
                </div>

                <div class="sidebar-footer">
                    <a href="notifications-profile.html" class="user-menu-btn">
                        ${fmt.avatarHtml(currentSession.userId, currentSession.fullName)}
                        <div class="flex-1 truncate">
                            <div class="text-sm font-bold truncate" id="sidebar-user-name">${fmt.escapeHtml(fmt.firstName(currentSession.fullName))}</div>
                            <div class="text-xs text-subtle truncate">${fmt.escapeHtml(roleLabel)} · Personal account</div>
                        </div>
                        <span class="text-subtle">${icons.get('chevronDown')}</span>
                    </a>
                </div>
            </aside>
        `;

        const monthHtml = showMonthSwitcher ? `
            <div class="month-switcher" role="group" aria-label="Select month">
                <button type="button" class="month-switcher-btn" id="month-prev-btn" aria-label="Previous month">${icons.get('chevronLeft')}</button>
                <span class="month-switcher-label" id="month-switcher-label">${fmt.escapeHtml(fmt.monthLabel(period.year, period.month))}</span>
                <button type="button" class="month-switcher-btn" id="month-next-btn" aria-label="Next month">${icons.get('chevronRight')}</button>
            </div>
        ` : '';

        const topbarHtml = `
            <header class="topbar">
                <div class="topbar-left">
                    <button type="button" class="icon-btn mobile-menu-btn" id="mobile-menu-btn" aria-label="Open menu">
                        ${icons.get('menu')}
                    </button>
                    <nav class="breadcrumb" aria-label="Breadcrumb">
                        <a href="dashboard.html" class="inline-flex items-center gap-2 text-subtle">
                            ${icons.get('home')}
                            <span class="breadcrumb-home-label truncate">${fmt.escapeHtml(hh.householdName)}</span>
                        </a>
                        <span>/</span>
                        <span class="breadcrumb-current truncate">${fmt.escapeHtml(breadcrumb || '')}</span>
                    </nav>
                </div>
                <div class="topbar-right">
                    ${monthHtml}
                    <a href="notifications-profile.html" class="icon-btn" aria-label="Notifications">
                        ${icons.get('bell')}
                        <span id="topbar-unread-badge" class="notif-dot-badge hidden">0</span>
                    </a>
                    <a href="notifications-profile.html" title="${fmt.escapeHtml(currentSession.fullName)}">
                        ${fmt.avatarHtml(currentSession.userId, currentSession.fullName)}
                    </a>
                </div>
            </header>
        `;

        // Wrap existing #page-content inside .app-main without destroying children
        const mainWrap = document.createElement('div');
        mainWrap.className = 'app-main';
        mainWrap.innerHTML = topbarHtml;
        mainWrap.appendChild(mainContent);

        shell.insertAdjacentHTML('afterbegin', sidebarHtml);
        shell.appendChild(mainWrap);

        // Mobile drawer toggle
        const sidebar = document.getElementById('app-sidebar');
        const backdrop = document.getElementById('sidebar-backdrop');
        const menuBtn = document.getElementById('mobile-menu-btn');
        const toggleDrawer = (open) => {
            sidebar.classList.toggle('is-open', open);
            backdrop.classList.toggle('is-open', open);
        };
        if (menuBtn) menuBtn.addEventListener('click', () => toggleDrawer(true));
        if (backdrop) backdrop.addEventListener('click', () => toggleDrawer(false));

        // Month switcher events
        const prevBtn = document.getElementById('month-prev-btn');
        const nextBtn = document.getElementById('month-next-btn');
        if (prevBtn) {
            prevBtn.addEventListener('click', () => {
                const cur = storage.getPeriod();
                const next = storage.setPeriod(cur.year, cur.month - 1);
                renderMonthLabel();
                periodChangeListeners.forEach((fn) => fn(next));
            });
        }
        if (nextBtn) {
            nextBtn.addEventListener('click', () => {
                const cur = storage.getPeriod();
                const next = storage.setPeriod(cur.year, cur.month + 1);
                renderMonthLabel();
                periodChangeListeners.forEach((fn) => fn(next));
            });
        }

        await refreshUnreadBadge();
        return { session: currentSession, household: hh, period: storage.getPeriod() };
    }

    function updateHouseholdInfo(hh) {
        if (!hh) return;
        const nameEl = document.getElementById('sidebar-hh-name');
        const countEl = document.getElementById('sidebar-hh-count');
        const homeLabels = document.querySelectorAll('.breadcrumb-home-label');
        if (nameEl) nameEl.textContent = hh.householdName;
        if (countEl) countEl.textContent = `${hh.memberCount} ${hh.memberCount === 1 ? 'flatmate' : 'flatmates'}`;
        homeLabels.forEach((el) => { el.textContent = hh.householdName; });
    }

    function updateUserName(fullName) {
        const el = document.getElementById('sidebar-user-name');
        if (el) el.textContent = fmt.firstName(fullName);
    }

    return Object.freeze({
        init,
        getSession,
        onPeriodChange,
        refreshUnreadBadge,
        updateHouseholdInfo,
        updateUserName
    });
})();
