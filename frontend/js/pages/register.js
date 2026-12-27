/* ============================================================================
 * SplitSphere — Register Page Controller
 * ============================================================================ */

(function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const toast = window.SplitSphereToast;

    document.getElementById('brand-logo').innerHTML = icons.get('logo');
    document.getElementById('auth-illustration').innerHTML = icons.HOUSE_ILLUSTRATION;
    document.getElementById('submit-arrow').innerHTML = icons.get('arrowRight');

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

    function setErr(id, msg) {
        const el = document.getElementById(id);
        if (el) el.textContent = msg || '';
    }

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        ['err-name', 'err-email', 'err-password', 'err-confirm'].forEach((id) => setErr(id, ''));

        const fullName = document.getElementById('reg-name').value.trim();
        const email = document.getElementById('reg-email').value.trim();
        const phone = document.getElementById('reg-phone').value.trim();
        const password = document.getElementById('reg-password').value;
        const confirm = document.getElementById('reg-confirm').value;

        let valid = true;
        if (fullName.length < 2) { setErr('err-name', 'Enter your full name (at least 2 characters).'); valid = false; }
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { setErr('err-email', 'Enter a valid email address.'); valid = false; }
        if (password.length < 8) {
            setErr('err-password', 'Password must be at least 8 characters long.');
            valid = false;
        } else if (!/[a-zA-Z]/.test(password) || !/\d/.test(password)) {
            setErr('err-password', 'Password must contain at least one letter and one digit.');
            valid = false;
        }
        if (confirm !== password) { setErr('err-confirm', 'Passwords do not match.'); valid = false; }
        if (!valid) return;

        submitBtn.disabled = true;
        try {
            await api.register({ fullName, email, phone: phone || undefined, password });
            toast.success('Account created! Log in to continue.');
            window.setTimeout(() => {
                window.location.href = `login.html?registered=1&email=${encodeURIComponent(email)}`;
            }, 350);
        } catch (err) {
            const fieldMap = { fullName: 'err-name', email: 'err-email', password: 'err-password' };
            if (Array.isArray(err.errors) && err.errors.length > 0) {
                err.errors.forEach((fe) => {
                    const targetId = fieldMap[fe.field];
                    if (targetId) setErr(targetId, fe.message);
                });
            }
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(err.message || 'Registration failed.')}</span></div>`;
        } finally {
            submitBtn.disabled = false;
        }
    });
})();
