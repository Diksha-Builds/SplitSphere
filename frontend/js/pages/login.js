/* ============================================================================
 * SplitSphere — Login Page Controller
 * ============================================================================ */

(function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;

    document.getElementById('brand-logo').innerHTML = icons.get('logo');
    document.getElementById('auth-illustration').innerHTML = icons.HOUSE_ILLUSTRATION;
    document.getElementById('submit-arrow').innerHTML = icons.get('arrowRight');

    const themeBtn = document.getElementById('auth-theme-toggle');
    if (themeBtn) {
        const syncTheme = () => {
            const isDark = storage.getTheme() === 'dark';
            themeBtn.innerHTML = icons.get(isDark ? 'sun' : 'moon');
            themeBtn.setAttribute('aria-label', isDark ? 'Switch to light mode' : 'Switch to dark mode');
            themeBtn.setAttribute('title', isDark ? 'Switch to light mode' : 'Switch to dark mode');
        };
        syncTheme();
        themeBtn.addEventListener('click', () => { storage.toggleTheme(); syncTheme(); });
    }

    const demoBox = document.getElementById('demo-accounts-box');
    if (!api.isMock() && demoBox) demoBox.classList.add('hidden');

    const pwInput = document.getElementById('login-password');
    const toggleBtn = document.getElementById('toggle-pw');
    toggleBtn.innerHTML = icons.get('eye');
    toggleBtn.addEventListener('click', () => {
        const show = pwInput.type === 'password';
        pwInput.type = show ? 'text' : 'password';
        toggleBtn.innerHTML = icons.get(show ? 'eyeOff' : 'eye');
    });

    const params = fmt.getQueryParams();
    const alertEl = document.getElementById('login-alert');
    const emailInput = document.getElementById('login-email');
    const rememberInput = document.getElementById('login-remember');

    const remembered = storage.getRememberedUser();
    if (remembered && remembered.firstName) {
        document.getElementById('login-title').textContent = `Welcome ${remembered.firstName}`;
        if (remembered.householdName) {
            document.getElementById('login-subtitle').textContent = `Log in to check in on your ${remembered.householdName} expenses.`;
        }
        emailInput.value = remembered.email || '';
    }

    if (params.deleted === '1') {
        alertEl.innerHTML = `<div class="alert alert-info">${icons.get('info')}<span>Your account has been deleted and all sessions were signed out. You can register again anytime.</span></div>`;
    } else if (params.verified === '1') {
        alertEl.innerHTML = `<div class="alert alert-success">${icons.get('checkCircle')}<span>Email verified! Please log in to continue.</span></div>`;
        if (params.email) emailInput.value = params.email;
    } else if (params.registered === '1') {
        alertEl.innerHTML = `<div class="alert alert-success">${icons.get('checkCircle')}<span>Account created! Please log in to continue.</span></div>`;
        if (params.email) emailInput.value = params.email;
    }

    document.querySelectorAll('[data-demo-email]').forEach((btn) => {
        btn.addEventListener('click', () => {
            emailInput.value = btn.dataset.demoEmail;
            pwInput.value = 'Pass@123';
        });
    });

    const form = document.getElementById('login-form');
    const submitBtn = document.getElementById('login-submit');

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        document.getElementById('err-email').textContent = '';
        document.getElementById('err-password').textContent = '';

        const email = emailInput.value.trim();
        const password = pwInput.value;
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            document.getElementById('err-email').textContent = 'Enter a valid email address.';
            return;
        }
        if (!password) {
            document.getElementById('err-password').textContent = 'Enter your password.';
            return;
        }

        submitBtn.disabled = true;
        try {
            const res = await api.login({ email, password });
            const user = res.data;
            if (rememberInput.checked) {
                storage.setRememberedUser({
                    email: user.email,
                    firstName: fmt.firstName(user.fullName),
                    householdName: user.activeHousehold ? user.activeHousehold.householdName : ''
                });
            } else {
                storage.setRememberedUser(null);
            }
            if (user.activeHousehold) {
                window.location.href = 'dashboard.html';
            } else {
                window.location.href = 'onboarding.html';
            }
        } catch (err) {
            const unverified = Array.isArray(err.errors) && err.errors.some((x) => x && x.code === 'EMAIL_NOT_VERIFIED');
            if (unverified) {
                const verifyHref = `verify-email.html?email=${encodeURIComponent(email)}`;
                alertEl.innerHTML = `<div class="alert alert-warning">${icons.get('alert')}<span>${fmt.escapeHtml(err.message || 'Please verify your email before logging in.')} <a href="${verifyHref}" class="font-bold">Verify email now</a></span></div>`;
                return;
            }
            const mapped = fmt.applyFieldErrors(form, err, {
                email: { inputId: 'login-email', errorId: 'err-email' },
                password: { inputId: 'login-password', errorId: 'err-password' }
            });
            const summary = mapped ? (err.message || 'Please check your login details.') : fmt.formatErrorSummary(err);
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(summary)}</span></div>`;
        } finally {
            submitBtn.disabled = false;
        }
    });
})();
