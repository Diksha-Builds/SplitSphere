/* ============================================================================
 * SplitSphere — Shared Constants & Approved Enumerations
 * Approved API enums preserved strictly per docs/api-contract.md v2.0.
 * UI displays CLEANING as "Supplies".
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

    MEMBERSHIP_STATUS: Object.freeze({
        ACTIVE: 'ACTIVE',
        LEFT: 'LEFT',
        REMOVED: 'REMOVED'
    }),

    EXPENSE_CATEGORIES: Object.freeze([
        { code: 'GROCERIES', label: 'Groceries', icon: 'cart' },
        { code: 'ELECTRICITY', label: 'Electricity', icon: 'bolt' },
        { code: 'INTERNET', label: 'Internet', icon: 'wifi' },
        { code: 'RENT', label: 'Rent', icon: 'home' },
        { code: 'GAS', label: 'Gas', icon: 'flame' },
        { code: 'WATER', label: 'Water', icon: 'droplet' },
        { code: 'CLEANING', label: 'Supplies', icon: 'box' },
        { code: 'MAINTENANCE', label: 'Maintenance', icon: 'wrench' },
        { code: 'OTHER', label: 'Other', icon: 'tag' }
    ]),

    SPLIT_METHODS: Object.freeze({
        M2_STANDARD: ['EQUAL', 'EXACT', 'PERCENTAGE', 'SHARE'],
        M3_FAIRNESS: ['DAYS_STAYED', 'CUSTOM_USAGE']
    }),

    SPLIT_METHOD_LABELS: Object.freeze({
        EQUAL: 'Equal',
        EXACT: 'Exact',
        PERCENTAGE: 'Percentage',
        SHARE: 'Shares',
        DAYS_STAYED: 'Days Stayed',
        CUSTOM_USAGE: 'Custom Usage'
    }),

    SETTLEMENT_STATUS: Object.freeze({
        AWAITING_PROOF: 'AWAITING_PROOF',
        PENDING: 'PENDING',
        VERIFIED: 'VERIFIED',
        REJECTED: 'REJECTED',
        CANCELLED: 'CANCELLED'
    }),

    PAYMENT_METHODS: Object.freeze([
        { code: 'UPI', label: 'UPI', icon: 'smartphone' },
        { code: 'BANK_TRANSFER', label: 'Bank', icon: 'bank' },
        { code: 'CASH', label: 'Cash', icon: 'cash' },
        { code: 'OTHER', label: 'Other', icon: 'wallet' }
    ]),

    ALLOCATION_ROLES: Object.freeze({
        DIRECT: 'DIRECT',
        DEBTOR_OFFSET: 'DEBTOR_OFFSET',
        CREDITOR_OFFSET: 'CREDITOR_OFFSET'
    }),

    NOTIFICATION_TYPES: Object.freeze([
        { code: 'EXPENSE_ADDED', label: 'Expense added', icon: 'box' },
        { code: 'BUDGET_EXCEEDED', label: 'Budget alert', icon: 'wallet' },
        { code: 'SETTLEMENT_PENDING', label: 'Settlement pending', icon: 'swap' },
        { code: 'SETTLEMENT_VERIFIED', label: 'Settlement verified', icon: 'checkCircle' },
        { code: 'SETTLEMENT_REJECTED', label: 'Settlement rejected', icon: 'xCircle' },
        { code: 'ADMIN_TRANSFERRED', label: 'Admin transferred', icon: 'shield' }
    ]),

    ACTIVITY_ENTITY_TYPES: Object.freeze([
        'HOUSEHOLD',
        'MEMBER',
        'INVITATION',
        'EXPENSE',
        'ADJUSTMENT',
        'SETTLEMENT',
        'ALLOCATION',
        'PAYMENT_PROOF',
        'BUDGET'
    ]),

    PROOF_RULES: Object.freeze({
        ALLOWED_EXTENSIONS: ['jpg', 'jpeg', 'png', 'pdf'],
        ALLOWED_MIME_TYPES: ['image/jpeg', 'image/png', 'application/pdf'],
        MAX_FILE_SIZE_BYTES: 5 * 1024 * 1024 // 5 MB
    }),

    NAV_ITEMS: Object.freeze([
        { id: 'dashboard', label: 'Dashboard', href: 'dashboard.html', icon: 'grid' },
        { id: 'settlements', label: 'Settlements', href: 'settlements.html', icon: 'swap' },
        { id: 'household', label: 'Household', href: 'household.html', icon: 'users' },
        { id: 'budget', label: 'Budget', href: 'budget.html', icon: 'pie' },
        { id: 'history', label: 'History', href: 'history.html', icon: 'history' },
        { id: 'notifications-profile', label: 'Notifications & Profile', href: 'notifications-profile.html', icon: 'bell' }
    ]),

    DEFAULT_PERIOD: Object.freeze({
        YEAR: 2026,
        MONTH: 12
    })
});
