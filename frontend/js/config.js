/* ============================================================================
 * SplitSphere — Runtime Frontend Configuration (Phase 0)
 * Same-origin WAR deployment on Apache Tomcat 10.1 (/splitsphere)
 * Set USE_MOCK to false during Phase 5 live integration.
 * ============================================================================ */

window.SPLITSPHERE_CONFIG = Object.freeze({
    API_BASE_URL: '/splitsphere/api/v1',
    USE_MOCK: false,
    REQUEST_TIMEOUT_MS: 15000
});
