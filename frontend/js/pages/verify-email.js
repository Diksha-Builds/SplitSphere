/* ============================================================================
 * SplitSphere — Verify Email (6-digit OTP) Page Controller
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

    const params = fmt.getQueryParams();
    const form = document.getElementById('verify-form');
    const alertEl = document.getElementById('verify-alert');
    const emailInput = document.getElementById('verify-email');
    const otpInput = document.getElementById('verify-otp');
    const submitBtn = document.getElementById('verify-submit');
    const resendBtn = document.getElementById('resend-otp-btn');

    if (params.email) {
        emailInput.value = params.email;
    }
    if (params.sent === '1') {
        alertEl.innerHTML = `<div class="alert alert-info">${icons.get('info')}<span>We sent a 6-digit verification code to your email address.</span></div>`;
    } else if (params.sent === '0') {
        alertEl.innerHTML = `<div class="alert alert-warning">${icons.get('alert')}<span>Your account was created, but the verification email could not be sent. Click <strong>Resend OTP</strong> to try again.</span></div>`;
    }

    let cooldownTimer = null;
    function startCooldown(seconds) {
        let remaining = seconds;
        if (cooldownTimer) window.clearInterval(cooldownTimer);
        resendBtn.disabled = true;
        resendBtn.textContent = `Resend in ${remaining}s`;
        cooldownTimer = window.setInterval(() => {
            remaining -= 1;
            if (remaining <= 0) {
                window.clearInterval(cooldownTimer);
                cooldownTimer = null;
                resendBtn.disabled = false;
                resendBtn.textContent = 'Resend OTP';
            } else {
                resendBtn.textContent = `Resend in ${remaining}s`;
            }
        }, 1000);
    }

    otpInput.addEventListener('input', () => {
        otpInput.value = otpInput.value.replace(/\D/g, '').slice(0, 6);
    });

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        alertEl.innerHTML = '';
        fmt.clearFieldErrors(form, ['err-verify-email', 'err-verify-otp']);

        const email = emailInput.value.trim();
        const otp = otpInput.value.trim();
        let valid = true;
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            document.getElementById('err-verify-email').textContent = 'Please enter a valid email address.';
            emailInput.classList.add('is-invalid');
            valid = false;
        }
        if (!/^\d{6}$/.test(otp)) {
            document.getElementById('err-verify-otp').textContent = 'Enter the 6-digit numeric verification code.';
            otpInput.classList.add('is-invalid');
            valid = false;
        }
        if (!valid) return;

        submitBtn.disabled = true;
        try {
            await api.verifyEmail({ email, otp });
            toast.success('Email verified! You can now log in.');
            window.setTimeout(() => {
                window.location.href = `login.html?verified=1&email=${encodeURIComponent(email)}`;
            }, 350);
        } catch (err) {
            const mapped = fmt.applyFieldErrors(form, err, {
                email: { inputId: 'verify-email', errorId: 'err-verify-email' },
                otp: { inputId: 'verify-otp', errorId: 'err-verify-otp' }
            });
            const summary = mapped ? (err.message || 'Verification failed.') : fmt.formatErrorSummary(err);
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(summary)}</span></div>`;
        } finally {
            submitBtn.disabled = false;
        }
    });

    resendBtn.addEventListener('click', async () => {
        alertEl.innerHTML = '';
        fmt.clearFieldErrors(form, ['err-verify-email', 'err-verify-otp']);

        const email = emailInput.value.trim();
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            document.getElementById('err-verify-email').textContent = 'Please enter your email address first.';
            emailInput.classList.add('is-invalid');
            return;
        }

        resendBtn.disabled = true;
        resendBtn.textContent = 'Sending…';
        try {
            const res = await api.resendOtp({ email });
            const sent = res.data && res.data.emailSent;
            alertEl.innerHTML = `<div class="alert alert-success">${icons.get('checkCircle')}<span>${fmt.escapeHtml(res.message || 'Verification code sent.')}</span></div>`;
            if (sent) {
                startCooldown(60);
            } else {
                resendBtn.disabled = false;
                resendBtn.textContent = 'Resend OTP';
            }
        } catch (err) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(fmt.formatErrorSummary(err))}</span></div>`;
            resendBtn.disabled = false;
            resendBtn.textContent = 'Resend OTP';
        }
    });
})();
