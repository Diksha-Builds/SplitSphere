/* ============================================================================
 * SplitSphere — Onboarding Page (Create or Join Household)
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;

    document.getElementById('brand-logo').innerHTML = icons.get('logo');
    document.getElementById('auth-illustration').innerHTML = icons.HOUSE_ILLUSTRATION;
    if (!api.isMock()) {
        document.getElementById('demo-code-hint').textContent = 'Ask your household Admin for an active invite code.';
    }

    try {
        const res = await api.me();
        if (res.data.activeHousehold) {
            window.location.replace('dashboard.html');
            return;
        }
        document.getElementById('onboard-greeting').textContent = `Welcome, ${fmt.firstName(res.data.fullName)}`;
    } catch (_err) {
        window.location.replace('login.html');
        return;
    }

    const tabCreate = document.getElementById('tab-create');
    const tabJoin = document.getElementById('tab-join');
    const formCreate = document.getElementById('create-hh-form');
    const formJoin = document.getElementById('join-hh-form');
    const alertEl = document.getElementById('onboard-alert');

    function setTab(mode) {
        alertEl.innerHTML = '';
        tabCreate.classList.toggle('is-active', mode === 'create');
        tabJoin.classList.toggle('is-active', mode === 'join');
        formCreate.classList.toggle('hidden', mode !== 'create');
        formJoin.classList.toggle('hidden', mode !== 'join');
    }

    tabCreate.addEventListener('click', () => setTab('create'));
    tabJoin.addEventListener('click', () => setTab('join'));

    formCreate.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        const householdName = document.getElementById('hh-name').value.trim();
        const address = document.getElementById('hh-address').value.trim();
        if (householdName.length < 2) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Enter a household name (at least 2 characters).</span></div>`;
            return;
        }
        const btn = document.getElementById('create-hh-btn');
        btn.disabled = true;
        try {
            const res = await api.createHousehold({ householdName, address });
            const rem = storage.getRememberedUser();
            if (rem) storage.setRememberedUser({ ...rem, householdName: res.data.householdName });
            window.location.href = 'dashboard.html';
        } catch (err) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(err.message)}</span></div>`;
        } finally {
            btn.disabled = false;
        }
    });

    formJoin.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        const inviteCode = document.getElementById('hh-code').value.trim().toUpperCase();
        if (!inviteCode) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Please enter an invite code.</span></div>`;
            return;
        }
        const btn = document.getElementById('join-hh-btn');
        btn.disabled = true;
        try {
            const res = await api.joinHousehold({ inviteCode });
            const rem = storage.getRememberedUser();
            if (rem) storage.setRememberedUser({ ...rem, householdName: res.data.householdName });
            window.location.href = 'dashboard.html';
        } catch (err) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(err.message)}</span></div>`;
        } finally {
            btn.disabled = false;
        }
    });

    document.getElementById('onboard-logout-btn').addEventListener('click', async () => {
        await api.logout();
        window.location.href = 'login.html';
    });
})();
