/* ============================================================================
 * SplitSphere — Runtime Frontend Configuration
 * Automatically supports:
 *   - Same-origin Tomcat WAR deployment (e.g., http://localhost:8080/splitsphere/)
 *   - VS Code Live Server / local static dev server (e.g., http://localhost:5500)
 *     pointing requests at http://localhost:8080/splitsphere/api/v1
 *   - Optional explicit override via window.SPLITSPHERE_API_BASE_URL
 * ============================================================================ */

(function () {
    function detectApiBaseUrl() {
        if (window.SPLITSPHERE_API_BASE_URL) {
            return String(window.SPLITSPHERE_API_BASE_URL).replace(/\/+$/, '');
        }
        const loc = window.location;
        const port = loc.port || '';
        const isLocalDevServer = (loc.hostname === 'localhost' || loc.hostname === '127.0.0.1')
            && (port === '5500' || port === '5501' || port === '3000' || port === '5173');

        if (isLocalDevServer || loc.protocol === 'file:') {
            return 'http://localhost:8080/splitsphere/api/v1';
        }

        // Same-origin deployment: derive context path dynamically (handles /splitsphere or root /)
        const segments = loc.pathname.split('/').filter(Boolean);
        const context = (segments.length > 0 && segments[0] !== 'pages' && !segments[0].endsWith('.html'))
            ? `/${segments[0]}`
            : '';
        return `${context}/api/v1`;
    }

    const apiBaseUrl = detectApiBaseUrl();
    const isCrossOrigin = /^https?:\/\//i.test(apiBaseUrl) && !apiBaseUrl.startsWith(window.location.origin);

    window.SPLITSPHERE_CONFIG = Object.freeze({
        API_BASE_URL: apiBaseUrl,
        IS_CROSS_ORIGIN: isCrossOrigin,
        USE_MOCK: false,
        REQUEST_TIMEOUT_MS: 15000
    });
})();
