/* ============================================================================
 * SplitSphere — Formatting, Escaping & Validation Helpers
 * ============================================================================ */

window.SplitSphereFormat = (function () {
    const c = window.SPLITSPHERE_CONSTANTS;
    const MONTH_NAMES = [
        'January', 'February', 'March', 'April', 'May', 'June',
        'July', 'August', 'September', 'October', 'November', 'December'
    ];
    const MONTH_SHORT = [
        'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
        'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'
    ];

    function escapeHtml(value) {
        if (value === null || value === undefined) return '';
        return String(value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function toPaise(amount) {
        const n = Number(amount);
        if (!Number.isFinite(n)) return 0;
        return Math.round(n * 100);
    }

    function fromPaise(paise) {
        return Number((Number(paise || 0) / 100).toFixed(2));
    }

    function currency(amount, options = {}) {
        const num = Number(amount || 0);
        const showDecimals = options.decimals === 'always'
            ? true
            : options.decimals === 'never'
                ? false
                : Math.abs(num - Math.round(num)) > 0.001;
        const abs = Math.abs(num);
        const formatted = abs.toLocaleString(c.CURRENCY.LOCALE, {
            minimumFractionDigits: showDecimals ? 2 : 0,
            maximumFractionDigits: showDecimals ? 2 : 0
        });
        const sign = num < -0.001 ? '-' : (options.signed && num > 0.001 ? '+' : '');
        return `${sign}${c.CURRENCY.SYMBOL}${formatted}`;
    }

    function number(value, decimals = 0) {
        const num = Number(value || 0);
        return num.toLocaleString(c.CURRENCY.LOCALE, {
            minimumFractionDigits: decimals,
            maximumFractionDigits: decimals
        });
    }

    function shortDate(isoDate) {
        if (!isoDate) return '—';
        const d = parseDate(isoDate);
        if (!d) return String(isoDate);
        const day = String(d.getDate()).padStart(2, '0');
        return `${day} ${MONTH_SHORT[d.getMonth()]}`;
    }

    function fullDate(isoDate) {
        if (!isoDate) return '—';
        const d = parseDate(isoDate);
        if (!d) return String(isoDate);
        const day = String(d.getDate()).padStart(2, '0');
        return `${day} ${MONTH_SHORT[d.getMonth()]} ${d.getFullYear()}`;
    }

    function dateTime(isoString) {
        if (!isoString) return '—';
        const d = new Date(isoString);
        if (Number.isNaN(d.getTime())) return String(isoString);
        const day = String(d.getDate()).padStart(2, '0');
        let hours = d.getHours();
        const mins = String(d.getMinutes()).padStart(2, '0');
        const ampm = hours >= 12 ? 'PM' : 'AM';
        hours = hours % 12 || 12;
        return `${day} ${MONTH_SHORT[d.getMonth()]} · ${hours}:${mins} ${ampm}`;
    }

    function parseDate(isoDate) {
        if (!isoDate) return null;
        if (typeof isoDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(isoDate)) {
            const [y, m, d] = isoDate.split('-').map(Number);
            return new Date(y, m - 1, d);
        }
        const d = new Date(isoDate);
        return Number.isNaN(d.getTime()) ? null : d;
    }

    function monthLabel(year, month) {
        const mIdx = Math.max(0, Math.min(11, Number(month) - 1));
        return `${MONTH_NAMES[mIdx]} ${year}`;
    }

    function monthName(month) {
        const mIdx = Math.max(0, Math.min(11, Number(month) - 1));
        return MONTH_NAMES[mIdx];
    }

    function monthShort(month) {
        const mIdx = Math.max(0, Math.min(11, Number(month) - 1));
        return MONTH_SHORT[mIdx];
    }

    function firstName(fullName) {
        if (!fullName) return '';
        return String(fullName).trim().split(/\s+/)[0];
    }

    function initials(fullName) {
        if (!fullName) return '?';
        const parts = String(fullName).trim().split(/\s+/).filter(Boolean);
        if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
        return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
    }

    function categoryMeta(code) {
        return c.EXPENSE_CATEGORIES.find((cat) => cat.code === code)
            || { code: code || 'OTHER', label: code || 'Other', icon: 'tag' };
    }

    function categoryLabel(code) {
        return categoryMeta(code).label;
    }

    function paymentMethodLabel(code) {
        const legacy = {
            UPI: 'UPI',
            CASH: 'Cash',
            BANK_TRANSFER: 'Bank Transfer',
            OTHER: 'Other'
        };
        if (code && legacy[code]) return legacy[code];
        const found = c.PAYMENT_METHODS.find((m) => m.code === code);
        return found ? found.label : (code || 'Other');
    }

    function splitMethodLabel(code) {
        return c.SPLIT_METHOD_LABELS[code] || code || 'Equal';
    }

    function statusBadge(status) {
        const map = {
            RECORDED: { label: 'Recorded', cls: 'badge-success' },
            VERIFIED: { label: 'Verified', cls: 'badge-success' },
            PENDING: { label: 'Pending', cls: 'badge-warning' },
            AWAITING_PROOF: { label: 'Awaiting proof', cls: 'badge-danger' },
            REJECTED: { label: 'Rejected', cls: 'badge-danger' },
            CANCELLED: { label: 'Cancelled', cls: 'badge-neutral' },
            UNSETTLED: { label: 'Unsettled', cls: 'badge-danger' },
            PARTIAL: { label: 'Partial', cls: 'badge-warning' },
            SETTLED: { label: 'Settled', cls: 'badge-success' },
            SELF_PAID: { label: 'Self paid', cls: 'badge-lavender' }
        };
        const info = map[status] || { label: status || 'Unknown', cls: 'badge-neutral' };
        return `<span class="badge ${info.cls}">${escapeHtml(info.label)}</span>`;
    }

    function avatarHtml(userId, name, sizeClass = '') {
        const tone = Math.abs(Number(userId || 0)) % 5;
        return `<span class="avatar ${sizeClass} avatar-tone-${tone}" title="${escapeHtml(name)}">${escapeHtml(initials(name))}</span>`;
    }

    function validatePassword(password) {
        const pw = String(password || '');
        if (pw.length < 8) {
            return { valid: false, message: 'Password must be at least 8 characters long and include at least one letter and one digit.' };
        }
        if (!/[A-Za-z]/.test(pw) || !/\d/.test(pw)) {
            return { valid: false, message: 'Password must contain at least one letter and one digit.' };
        }
        return { valid: true };
    }

    /**
     * Maps backend field-level errors ({ field, code, message }) onto form error
     * elements and highlights invalid inputs. Returns true if at least one field
     * error was rendered inline; otherwise returns false so caller can show alert.
     */
    function applyFieldErrors(rootEl, err, fieldMap = {}) {
        if (!rootEl || !err || !Array.isArray(err.errors) || !err.errors.length) {
            return false;
        }
        let mappedAny = false;
        err.errors.forEach((fe) => {
            if (!fe || !fe.field) return;
            const entry = fieldMap[fe.field];
            if (!entry) return;
            const errEl = typeof entry.errorId === 'string'
                ? (rootEl.querySelector(`#${entry.errorId}`) || document.getElementById(entry.errorId))
                : null;
            const inputEl = typeof entry.inputId === 'string'
                ? (rootEl.querySelector(`#${entry.inputId}`) || document.getElementById(entry.inputId))
                : null;
            if (errEl) {
                errEl.textContent = fe.message || err.message || 'Invalid value.';
                mappedAny = true;
            }
            if (inputEl) {
                inputEl.classList.add('is-invalid');
                mappedAny = true;
            }
        });
        return mappedAny;
    }

    function clearFieldErrors(rootEl, errorIds = []) {
        if (!rootEl) return;
        errorIds.forEach((id) => {
            const el = rootEl.querySelector(`#${id}`) || document.getElementById(id);
            if (el) el.textContent = '';
        });
        rootEl.querySelectorAll('.is-invalid').forEach((el) => el.classList.remove('is-invalid'));
    }

    function formatErrorSummary(err) {
        if (!err) return 'Something went wrong. Please try again.';
        if (Array.isArray(err.errors) && err.errors.length) {
            const msgs = err.errors.map((e) => e && e.message).filter(Boolean);
            if (msgs.length) return msgs.join(' ');
        }
        return err.message || 'Something went wrong. Please try again.';
    }

    function validateFile(file) {
        if (!file) return { valid: false, message: 'Please choose a file.' };
        const ext = (file.name.split('.').pop() || '').toLowerCase();
        if (!c.PROOF_RULES.ALLOWED_EXTENSIONS.includes(ext)) {
            return { valid: false, message: 'Only JPG, JPEG, PNG, or PDF files are allowed.' };
        }
        if (file.type && !c.PROOF_RULES.ALLOWED_MIME_TYPES.includes(file.type)) {
            return { valid: false, message: 'Invalid file type. Use JPG, PNG, or PDF.' };
        }
        if (file.size > c.PROOF_RULES.MAX_FILE_SIZE_BYTES) {
            return { valid: false, message: 'File size must not exceed 5 MB.' };
        }
        return { valid: true };
    }

    function todayIso() {
        const d = new Date();
        const y = d.getFullYear();
        const m = String(d.getMonth() + 1).padStart(2, '0');
        const day = String(d.getDate()).padStart(2, '0');
        return `${y}-${m}-${day}`;
    }

    function getQueryParams() {
        const params = new URLSearchParams(window.location.search);
        const out = {};
        params.forEach((v, k) => { out[k] = v; });
        return out;
    }

    function greeting() {
        const h = new Date().getHours();
        if (h < 12) return 'Good morning';
        if (h < 17) return 'Good afternoon';
        return 'Good evening';
    }

    return Object.freeze({
        escapeHtml,
        toPaise,
        fromPaise,
        currency,
        number,
        shortDate,
        fullDate,
        dateTime,
        monthLabel,
        monthName,
        monthShort,
        firstName,
        initials,
        categoryMeta,
        categoryLabel,
        paymentMethodLabel,
        splitMethodLabel,
        statusBadge,
        avatarHtml,
        validatePassword,
        applyFieldErrors,
        clearFieldErrors,
        formatErrorSummary,
        validateFile,
        todayIso,
        getQueryParams,
        greeting
    });
})();
