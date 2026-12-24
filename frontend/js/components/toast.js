/* ============================================================================
 * SplitSphere — Toast Notification Component
 * ============================================================================ */

window.SplitSphereToast = (function () {
    const icons = window.SplitSphereIcons;
    const fmt = window.SplitSphereFormat;
    let container = null;

    function ensureContainer() {
        if (container && document.body.contains(container)) return container;
        container = document.createElement('div');
        container.className = 'toast-container';
        container.setAttribute('aria-live', 'polite');
        container.setAttribute('aria-atomic', 'false');
        document.body.appendChild(container);
        return container;
    }

    function show(message, type = 'info', durationMs = 3600) {
        const root = ensureContainer();
        const iconMap = {
            success: 'checkCircle',
            error: 'xCircle',
            warning: 'alert',
            info: 'info'
        };
        const el = document.createElement('div');
        el.className = `toast toast-${type}`;
        el.innerHTML = `
            <span class="${type === 'success' ? 'text-success' : type === 'error' ? 'text-danger' : type === 'warning' ? 'text-warning' : ''}">${icons.get(iconMap[type] || 'info')}</span>
            <div class="flex-1">${fmt.escapeHtml(message)}</div>
            <button type="button" class="text-subtle" aria-label="Dismiss" style="padding:2px;">${icons.get('x')}</button>
        `;
        const closeBtn = el.querySelector('button');
        const remove = () => {
            if (el.parentNode) el.parentNode.removeChild(el);
        };
        closeBtn.addEventListener('click', remove);
        root.appendChild(el);
        if (durationMs > 0) {
            window.setTimeout(remove, durationMs);
        }
    }

    return Object.freeze({
        show,
        success: (msg, ms) => show(msg, 'success', ms),
        error: (msg, ms) => show(msg, 'error', ms || 4600),
        warning: (msg, ms) => show(msg, 'warning', ms),
        info: (msg, ms) => show(msg, 'info', ms)
    });
})();
