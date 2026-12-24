/* ============================================================================
 * SplitSphere — Local Storage & Selected Period Helper
 * ============================================================================ */

window.SplitSphereStorage = (function () {
    const KEYS = Object.freeze({
        MOCK_DB: 'splitsphere_mock_db_v2',
        REMEMBERED: 'splitsphere_remembered_user',
        PERIOD: 'splitsphere_selected_period'
    });

    function readJson(key, fallback = null) {
        try {
            const raw = window.localStorage.getItem(key);
            return raw ? JSON.parse(raw) : fallback;
        } catch (_err) {
            return fallback;
        }
    }

    function writeJson(key, value) {
        try {
            window.localStorage.setItem(key, JSON.stringify(value));
            return true;
        } catch (_err) {
            return false;
        }
    }

    function remove(key) {
        try {
            window.localStorage.removeItem(key);
        } catch (_err) {
            // ignore storage errors
        }
    }

    function getPeriod() {
        const def = window.SPLITSPHERE_CONSTANTS.DEFAULT_PERIOD;
        const stored = readJson(KEYS.PERIOD, null);
        if (stored && Number.isInteger(stored.year) && stored.month >= 1 && stored.month <= 12) {
            return stored;
        }
        return { year: def.YEAR, month: def.MONTH };
    }

    function setPeriod(year, month) {
        let y = Number(year);
        let m = Number(month);
        if (m < 1) { m = 12; y -= 1; }
        if (m > 12) { m = 1; y += 1; }
        const next = { year: y, month: m };
        writeJson(KEYS.PERIOD, next);
        return next;
    }

    function getRememberedUser() {
        return readJson(KEYS.REMEMBERED, null);
    }

    function setRememberedUser(info) {
        if (!info) {
            remove(KEYS.REMEMBERED);
            return;
        }
        writeJson(KEYS.REMEMBERED, info);
    }

    return Object.freeze({
        KEYS,
        readJson,
        writeJson,
        remove,
        getPeriod,
        setPeriod,
        getRememberedUser,
        setRememberedUser
    });
})();
