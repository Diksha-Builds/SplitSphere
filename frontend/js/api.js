/* ============================================================================
 * SplitSphere — Same-Origin API Client Shell (Phase 0 Skeleton)
 * No module endpoints implemented yet (Phases 1–5).
 * Mirrors docs/api-contract.md response envelope:
 *   { success: boolean, message: string, data: any, errors: Array }
 * ============================================================================ */

window.SplitSphereApi = (function () {
    const config = window.SPLITSPHERE_CONFIG;

    async function request(path, options = {}) {
        if (config.USE_MOCK) {
            throw new Error(`Mock mode active — route "${path}" is not implemented in Phase 0.`);
        }

        const isFormData = options.body instanceof FormData;
        const headers = { ...(options.headers || {}) };
        if (!isFormData && options.body && !headers['Content-Type']) {
            headers['Content-Type'] = 'application/json';
        }

        const response = await fetch(`${config.API_BASE_URL}${path}`, {
            credentials: 'same-origin',
            ...options,
            headers
        });

        const contentType = response.headers.get('Content-Type') || '';
        const payload = contentType.includes('application/json')
            ? await response.json()
            : null;

        if (!response.ok) {
            const error = new Error((payload && payload.message) || `Request failed (${response.status})`);
            error.status = response.status;
            error.errors = (payload && payload.errors) || [];
            throw error;
        }

        return payload;
    }

    return Object.freeze({
        request
    });
})();
