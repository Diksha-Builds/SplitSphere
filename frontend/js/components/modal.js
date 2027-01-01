/* ============================================================================
 * SplitSphere — Accessible Modal & Confirm Dialog Helper
 * ============================================================================ */

window.SplitSphereModal = (function () {
    const icons = window.SplitSphereIcons;
    const fmt = window.SplitSphereFormat;
    const stack = [];

    function open({ title, subtitle = '', bodyHtml = '', footerHtml = '', size = '', onClose = null }) {
        const prevFocus = document.activeElement;
        const backdrop = document.createElement('div');
        backdrop.className = 'modal-backdrop';
        backdrop.setAttribute('role', 'dialog');
        backdrop.setAttribute('aria-modal', 'true');
        backdrop.setAttribute('aria-label', title || 'Dialog');

        const sizeCls = size === 'lg' ? 'modal-lg' : size === 'sm' ? 'modal-sm' : '';
        backdrop.innerHTML = `
            <div class="modal-dialog ${sizeCls}">
                <div class="modal-header">
                    <div>
                        <h3 class="modal-title">${fmt.escapeHtml(title)}</h3>
                        ${subtitle ? `<p class="modal-subtitle">${fmt.escapeHtml(subtitle)}</p>` : ''}
                    </div>
                    <button type="button" class="modal-close" data-modal-close aria-label="Close">
                        ${icons.get('x')}
                    </button>
                </div>
                <div class="modal-body">${bodyHtml}</div>
                ${footerHtml ? `<div class="modal-footer">${footerHtml}</div>` : ''}
            </div>
        `;

        const handle = {
            el: backdrop,
            body: backdrop.querySelector('.modal-body'),
            footer: backdrop.querySelector('.modal-footer'),
            close() {
                const idx = stack.indexOf(handle);
                if (idx >= 0) stack.splice(idx, 1);
                document.removeEventListener('keydown', onKey);
                if (backdrop.parentNode) backdrop.parentNode.removeChild(backdrop);
                if (prevFocus && typeof prevFocus.focus === 'function') prevFocus.focus();
                if (typeof onClose === 'function') onClose();
            }
        };

        const onKey = (e) => {
            if (e.key === 'Escape' && stack[stack.length - 1] === handle) {
                handle.close();
            }
        };

        backdrop.addEventListener('click', (e) => {
            if (e.target === backdrop) handle.close();
        });
        backdrop.querySelector('[data-modal-close]').addEventListener('click', () => handle.close());

        document.body.appendChild(backdrop);
        document.addEventListener('keydown', onKey);
        stack.push(handle);

        const firstInput = backdrop.querySelector('input:not([type="hidden"]), select, textarea, button:not([data-modal-close])');
        if (firstInput) window.setTimeout(() => firstInput.focus(), 20);

        return handle;
    }

    function confirm({ title = 'Are you sure?', message = '', confirmText = 'Confirm', cancelText = 'Cancel', danger = false }) {
        return new Promise((resolve) => {
            let decided = false;
            const handle = open({
                title,
                size: 'sm',
                bodyHtml: `<p class="text-sm text-muted">${fmt.escapeHtml(message)}</p>`,
                footerHtml: `
                    <button type="button" class="btn btn-secondary" data-confirm-cancel>${fmt.escapeHtml(cancelText)}</button>
                    <button type="button" class="btn ${danger ? 'btn-danger' : 'btn-primary'}" data-confirm-ok>${fmt.escapeHtml(confirmText)}</button>
                `,
                onClose: () => {
                    if (!decided) resolve(false);
                }
            });
            handle.el.querySelector('[data-confirm-cancel]').addEventListener('click', () => {
                decided = true;
                handle.close();
                resolve(false);
            });
            handle.el.querySelector('[data-confirm-ok]').addEventListener('click', () => {
                decided = true;
                handle.close();
                resolve(true);
            });
        });
    }

    return Object.freeze({ open, confirm });
})();
