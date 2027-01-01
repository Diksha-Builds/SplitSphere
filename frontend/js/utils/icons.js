/* ============================================================================
 * SplitSphere — Inline SVG Icon Library (Zero External Dependencies)
 * ============================================================================ */

window.SplitSphereIcons = (function () {
    const svg = (paths, viewBox = '0 0 24 24', extra = '') =>
        `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${viewBox}" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" ${extra}>${paths}</svg>`;

    const ICONS = Object.freeze({
        logo: `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="8.5"/><path d="M12 3.5c2.2 2.5 3.3 5.3 3.3 8.5s-1.1 6-3.3 8.5M3.5 12h17"/></svg>`,
        grid: svg('<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>'),
        swap: svg('<path d="m17 3 4 4-4 4"/><path d="M3 7h18"/><path d="m7 21-4-4 4-4"/><path d="M21 17H3"/>'),
        users: svg('<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>'),
        pie: svg('<path d="M21.21 15.89A10 10 0 1 1 8 2.83"/><path d="M22 12A10 10 0 0 0 12 2v10z"/>'),
        history: svg('<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l3 2"/>'),
        bell: svg('<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>'),
        home: svg('<path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5.5v-6.5h-5V21H4a1 1 0 0 1-1-1z"/>'),
        wallet: svg('<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M16 12h2"/><path d="M3 9h18"/>'),
        cart: svg('<circle cx="9" cy="20" r="1.2"/><circle cx="17" cy="20" r="1.2"/><path d="M3 4h2l2.4 10.5a2 2 0 0 0 2 1.5h7.6a2 2 0 0 0 1.9-1.4L21 8H6.1"/>'),
        bolt: svg('<path d="M13 2 4 14h7l-1 8 9-12h-7z"/>'),
        wifi: svg('<path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M1.42 9a16 16 0 0 1 21.16 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="19.5" r="1"/>'),
        droplet: svg('<path d="M12 2.7s6 6.5 6 11a6 6 0 0 1-12 0c0-4.5 6-11 6-11z"/>'),
        box: svg('<path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z"/><path d="m3.3 7 8.7 5 8.7-5"/><path d="M12 22V12"/>'),
        flame: svg('<path d="M12 2c1 4 4 5.5 4 9.5a4 4 0 0 1-8 0c0-2 .8-3.2 2-4.5 0 2 1 3 2 3 0-2.5-.5-5 0-8z"/>'),
        wrench: svg('<path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94z"/>'),
        tag: svg('<path d="M20.59 13.41 11 3.83H4v7l9.59 9.59a2 2 0 0 0 2.82 0l4.18-4.18a2 2 0 0 0 0-2.83z"/><circle cx="7.5" cy="7.5" r="1"/>'),
        plus: svg('<path d="M12 5v14M5 12h14"/>'),
        x: svg('<path d="M18 6 6 18M6 6l12 12"/>'),
        check: svg('<path d="m5 12 4.5 4.5L19 7"/>'),
        checkCircle: svg('<circle cx="12" cy="12" r="9"/><path d="m8.5 12 2.5 2.5 4.5-5"/>'),
        xCircle: svg('<circle cx="12" cy="12" r="9"/><path d="m9 9 6 6M15 9l-6 6"/>'),
        alert: svg('<path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z"/><path d="M12 9v4M12 17h.01"/>'),
        info: svg('<circle cx="12" cy="12" r="9"/><path d="M12 16v-4M12 8h.01"/>'),
        eye: svg('<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/>'),
        eyeOff: svg('<path d="M9.88 9.88a3 3 0 1 0 4.24 4.24"/><path d="M10.73 5.08A10.43 10.43 0 0 1 12 5c6.5 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68"/><path d="M6.61 6.61A13.526 13.526 0 0 0 2 12s3.5 7 10 7a9.74 9.74 0 0 0 5.39-1.61"/><path d="m2 2 20 20"/>'),
        arrowRight: svg('<path d="M5 12h14M13 6l6 6-6 6"/>'),
        arrowLeft: svg('<path d="M19 12H5M11 18l-6-6 6-6"/>'),
        chevronLeft: svg('<path d="m15 18-6-6 6-6"/>'),
        chevronRight: svg('<path d="m9 18 6-6-6-6"/>'),
        chevronDown: svg('<path d="m6 9 6 6 6-6"/>'),
        menu: svg('<path d="M4 6h16M4 12h16M4 18h16"/>'),
        logout: svg('<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5M21 12H9"/>'),
        mail: svg('<rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-10 6L2 7"/>'),
        calendar: svg('<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>'),
        receipt: svg('<path d="M4 2v20l2-1 2 1 2-1 2 1 2-1 2 1 2-1 2 1V2l-2 1-2-1-2 1-2-1-2 1-2-1-2 1Z"/><path d="M8 7h8M8 11h8M8 15h5"/>'),
        smartphone: svg('<rect x="6" y="2" width="12" height="20" rx="2"/><path d="M12 18h.01"/>'),
        bank: svg('<path d="M3 21h18M4 10h16M5 6l7-3 7 3M6 10v8M10 10v8M14 10v8M18 10v8"/>'),
        cash: svg('<rect x="2" y="6" width="20" height="12" rx="2"/><circle cx="12" cy="12" r="2.5"/><path d="M6 12h.01M18 12h.01"/>'),
        upload: svg('<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m17 8-5-5-5 5M12 3v12"/>'),
        download: svg('<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5M12 15V3"/>'),
        edit: svg('<path d="M12 20h9"/><path d="M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z"/>'),
        trash: svg('<path d="M3 6h18M8 6V4a1 1 0 0 1 1-1h6a1 1 0 0 1 1 1v2M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"/>'),
        shield: svg('<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>'),
        copy: svg('<rect x="9" y="9" width="13" height="13" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>'),
        sparkles: svg('<path d="m12 3-1.5 4.5L6 9l4.5 1.5L12 15l1.5-4.5L18 9l-4.5-1.5z"/><path d="m19 16-.8 2.2L16 19l2.2.8L19 22l.8-2.2L22 19l-2.2-.8z"/>'),
        search: svg('<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>'),
        file: svg('<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/>'),
        sliders: svg('<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6"/>'),
        sun: svg('<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/>'),
        moon: svg('<path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/>'),
        eye2: svg('<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z"/><circle cx="12" cy="12" r="3"/>')
    });

    const HOUSE_ILLUSTRATION = `
    <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 420 250" class="auth-illustration" aria-hidden="true">
        <line x1="20" y1="220" x2="400" y2="220" stroke="var(--lav-400)" stroke-width="2" stroke-linecap="round"/>
        <!-- Sparkles -->
        <path d="M84 110l4 10 10 4-10 4-4 10-4-10-10-4 10-4z" fill="var(--lav-300)"/>
        <path d="M332 108l5 12 12 5-12 5-5 12-5-12-12-5 12-5z" fill="var(--lav-300)"/>
        <circle cx="102" cy="96" r="4" fill="var(--lav-200)"/>
        <circle cx="310" cy="84" r="3.5" fill="var(--lav-200)"/>
        <!-- Chimney -->
        <rect x="256" y="54" width="22" height="46" rx="2" fill="var(--lav-400)"/>
        <!-- House Body -->
        <rect x="116" y="106" width="188" height="114" fill="var(--color-surface)" stroke="var(--lav-400)" stroke-width="2.5"/>
        <!-- Ground floor lavender band -->
        <rect x="117" y="182" width="186" height="37" fill="var(--lav-200)"/>
        <!-- Roof -->
        <polygon points="94,110 210,34 326,110" fill="var(--lav-400)"/>
        <polygon points="122,106 210,48 298,106" fill="var(--color-surface)" stroke="var(--lav-400)" stroke-width="2"/>
        <!-- Attic window -->
        <circle cx="210" cy="83" r="13" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="210" y1="70" x2="210" y2="96" stroke="var(--lav-400)" stroke-width="1.5"/>
        <line x1="197" y1="83" x2="223" y2="83" stroke="var(--lav-400)" stroke-width="1.5"/>
        <!-- Upper arch windows -->
        <path d="M138 142 v-14 a12 12 0 0 1 24 0 v14 z" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="150" y1="116" x2="150" y2="142" stroke="var(--lav-400)" stroke-width="1.5"/>
        <line x1="138" y1="129" x2="162" y2="129" stroke="var(--lav-400)" stroke-width="1.5"/>
        <path d="M198 142 v-14 a12 12 0 0 1 24 0 v14 z" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="210" y1="116" x2="210" y2="142" stroke="var(--lav-400)" stroke-width="1.5"/>
        <line x1="198" y1="129" x2="222" y2="129" stroke="var(--lav-400)" stroke-width="1.5"/>
        <path d="M258 142 v-14 a12 12 0 0 1 24 0 v14 z" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="270" y1="116" x2="270" y2="142" stroke="var(--lav-400)" stroke-width="1.5"/>
        <line x1="258" y1="129" x2="282" y2="129" stroke="var(--lav-400)" stroke-width="1.5"/>
        <!-- Middle windows -->
        <rect x="138" y="156" width="24" height="22" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="150" y1="156" x2="150" y2="178" stroke="var(--lav-400)" stroke-width="1.5"/>
        <rect x="198" y="156" width="24" height="22" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="210" y1="156" x2="210" y2="178" stroke="var(--lav-400)" stroke-width="1.5"/>
        <rect x="258" y="156" width="24" height="22" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="270" y1="156" x2="270" y2="178" stroke="var(--lav-400)" stroke-width="1.5"/>
        <!-- Ground windows -->
        <rect x="138" y="191" width="24" height="20" fill="var(--color-surface)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="150" y1="191" x2="150" y2="211" stroke="var(--lav-400)" stroke-width="1.5"/>
        <rect x="258" y="191" width="24" height="20" fill="var(--color-surface)" stroke="var(--lav-400)" stroke-width="2"/>
        <line x1="270" y1="191" x2="270" y2="211" stroke="var(--lav-400)" stroke-width="1.5"/>
        <!-- Door -->
        <path d="M194 220 v-20 a16 16 0 0 1 32 0 v20 z" fill="var(--lav-400)"/>
        <circle cx="218" cy="204" r="2.2" fill="var(--lav-100)"/>
        <!-- Plant -->
        <polygon points="58,196 84,196 80,220 62,220" fill="var(--lav-200)" stroke="var(--lav-400)" stroke-width="1.8"/>
        <path d="M71 196 Q60 176 52 162 M71 196 Q70 172 68 152 M71 196 Q82 174 90 162" stroke="var(--lav-400)" stroke-width="2" fill="none"/>
        <ellipse cx="52" cy="160" rx="6" ry="12" transform="rotate(-24 52 160)" fill="var(--lav-300)"/>
        <ellipse cx="68" cy="150" rx="6" ry="13" fill="var(--lav-200)" stroke="var(--lav-400)" stroke-width="1.5"/>
        <ellipse cx="90" cy="160" rx="6" ry="12" transform="rotate(24 90 160)" fill="var(--lav-300)"/>
        <!-- Books -->
        <rect x="318" y="208" width="54" height="12" rx="4" fill="var(--lav-300)" stroke="var(--plum-900)" stroke-width="1.4"/>
        <rect x="322" y="196" width="50" height="12" rx="4" fill="var(--lav-100)" stroke="var(--lav-400)" stroke-width="1.4"/>
        <rect x="316" y="184" width="56" height="12" rx="4" fill="var(--lav-200)" stroke="var(--lav-400)" stroke-width="1.4"/>
        <rect x="324" y="172" width="46" height="12" rx="4" fill="var(--color-surface)" stroke="var(--lav-400)" stroke-width="1.4"/>
    </svg>`;

    function get(name) {
        return ICONS[name] || ICONS.tag;
    }

    return Object.freeze({ get, HOUSE_ILLUSTRATION });
})();
