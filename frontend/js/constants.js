/* ============================================================================
 * SplitSphere — Shared Constants & Approved Enumerations (Phase 0)
 * ============================================================================ */

window.SPLITSPHERE_CONSTANTS = Object.freeze({
    CURRENCY: Object.freeze({
        CODE: 'INR',
        SYMBOL: '₹',
        LOCALE: 'en-IN'
    }),

    ROLES: Object.freeze({
        ADMIN: 'ADMIN',
        MEMBER: 'MEMBER'
    }),

    EXPENSE_CATEGORIES: Object.freeze([
        { code: 'GROCERIES', label: 'Groceries' },
        { code: 'ELECTRICITY', label: 'Electricity' },
        { code: 'INTERNET', label: 'Internet' },
        { code: 'RENT', label: 'Rent' },
        { code: 'GAS', label: 'Gas' },
        { code: 'WATER', label: 'Water' },
        { code: 'CLEANING', label: 'Cleaning' },
        { code: 'MAINTENANCE', label: 'Maintenance' },
        { code: 'OTHER', label: 'Other' }
    ]),

    SPLIT_METHODS: Object.freeze({
        M2_STANDARD: ['EQUAL', 'EXACT', 'PERCENTAGE', 'SHARE'],
        M3_FAIRNESS: ['DAYS_STAYED', 'CUSTOM_USAGE']
    }),

    SETTLEMENT_STATUS: Object.freeze({
        AWAITING_PROOF: 'AWAITING_PROOF',
        PENDING: 'PENDING',
        VERIFIED: 'VERIFIED',
        REJECTED: 'REJECTED',
        CANCELLED: 'CANCELLED'
    }),

    ALLOCATION_ROLES: Object.freeze({
        DIRECT: 'DIRECT',
        DEBTOR_OFFSET: 'DEBTOR_OFFSET',
        CREDITOR_OFFSET: 'CREDITOR_OFFSET'
    }),

    PROOF_RULES: Object.freeze({
        ALLOWED_EXTENSIONS: ['jpg', 'jpeg', 'png', 'pdf'],
        ALLOWED_MIME_TYPES: ['image/jpeg', 'image/png', 'application/pdf'],
        MAX_FILE_SIZE_BYTES: 5 * 1024 * 1024 // 5 MB
    })
});
