/* ============================================================================
 * SplitSphere — Register Page Controller
 * Matches authoritative backend validation rules (InputValidator.java):
 *   - Full name: 2–100 chars
 *   - Valid email
 *   - Password: >= 8 chars, at least 1 letter and 1 digit
 * Displays field-level backend errors inline.
 * ============================================================================ */

(function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const toast = window.SplitSphereToast;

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

    document.querySelectorAll('[data-toggle-pw]').forEach((btn) => {
        btn.innerHTML = icons.get('eye');
        btn.addEventListener('click', () => {
            const inp = document.getElementById(btn.dataset.togglePw);
            const show = inp.type === 'password';
            inp.type = show ? 'text' : 'password';
            btn.innerHTML = icons.get(show ? 'eyeOff' : 'eye');
        });
    });

    const form = document.getElementById('register-form');
    const alertEl = document.getElementById('register-alert');
    const submitBtn = document.getElementById('register-submit');

    const fieldMap = {
        fullName: { inputId: 'reg-name', errorId: 'err-name' },
        email: { inputId: 'reg-email', errorId: 'err-email' },
        phone: { inputId: 'reg-phone', errorId: 'err-phone' },
        password: { inputId: 'reg-password', errorId: 'err-password' }
    };

    function setErr(inputId, errId, msg) {
        const el = document.getElementById(errId);
        const inp = document.getElementById(inputId);
        if (el) el.textContent = msg || '';
        if (inp) inp.classList.toggle('is-invalid', Boolean(msg));
    }

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        fmt.clearFieldErrors(form, ['err-name', 'err-email', 'err-phone', 'err-password', 'err-confirm']);

        const fullName = document.getElementById('reg-name').value.trim();
        const email = document.getElementById('reg-email').value.trim();
        const phone = document.getElementById('reg-phone').value.trim();
        const password = document.getElementById('reg-password').value;
        const confirm = document.getElementById('reg-confirm').value;

        let valid = true;
        if (fullName.length < 2 || fullName.length > 100) {
            setErr('reg-name', 'err-name', 'Full name must be between 2 and 100 characters.');
            valid = false;
        }
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            setErr('reg-email', 'err-email', 'Please enter a valid email address.');
            valid = false;
        }
        const pwCheck = fmt.validatePassword(password);
        if (!pwCheck.valid) {
            setErr('reg-password', 'err-password', pwCheck.message);
            valid = false;
        }
        if (confirm !== password) {
            setErr('reg-confirm', 'err-confirm', 'Passwords do not match.');
            valid = false;
        }
        if (!valid) return;

        submitBtn.disabled = true;
        try {
            const res = await api.register({ fullName, email, phone: phone || undefined, password });
            const created = res && res.data;
            if (created && created.verificationRequired) {
                const sentFlag = created.emailSent ? '1' : '0';
                toast.success(created.emailSent ? 'Verification code sent to your email.' : 'Account created. Please resend the verification code.');
                window.setTimeout(() => {
                    window.location.href = `verify-email.html?email=${encodeURIComponent(email)}&sent=${sentFlag}`;
                }, 350);
            } else {
                toast.success('Account created! Log in to continue.');
                window.setTimeout(() => {
                    window.location.href = `login.html?registered=1&email=${encodeURIComponent(email)}`;
                }, 350);
            }
        } catch (err) {
            const mapped = fmt.applyFieldErrors(form, err, fieldMap);
            const summary = fmt.formatErrorSummary(err);
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(mapped ? (err.message || 'Please fix the highlighted fields.') : summary)}</span></div>`;
        } finally {
            submitBtn.disabled = false;
        }
    });
})();
