/* ============================================================================
 * SplitSphere — Stateful Mock API (Contract v2.0, localStorage-persisted)
 * Uses integer paise internally to avoid floating-point drift.
 * All totals, splits, obligations, optimization, budgets, and history are
 * dynamically computed from the persisted state.
 *
 * MOCK-ONLY methods (not in docs/api-contract.md):
 *   - updateProfileMockOnly
 *   - getPreferencesMockOnly / updatePreferencesMockOnly
 *   - resetDemoDataMockOnly
 *   - proof binary dataURL persistence inside proof record
 * ============================================================================ */

window.SplitSphereMockApi = (function () {
    const storage = window.SplitSphereStorage;
    const fmt = window.SplitSphereFormat;
    const c = window.SPLITSPHERE_CONSTANTS;

    const toP = fmt.toPaise;
    const fromP = fmt.fromPaise;

    function ok(data, message = 'OK', status = 200) {
        return Promise.resolve({ success: true, status, message, data, errors: [] });
    }

    function fail(message, status = 400, errors = []) {
        return Promise.resolve({ success: false, status, message, data: null, errors });
    }

    function makeEqualSplitsPaise(totalPaise, userIds) {
        const n = userIds.length;
        const base = Math.floor(totalPaise / n);
        let rem = totalPaise - base * n;
        return userIds.map((uid) => {
            const extra = rem > 0 ? 1 : 0;
            if (rem > 0) rem -= 1;
            return { userId: Number(uid), inputValue: 1, sharePaise: base + extra };
        });
    }

    function allocateProportionalPaise(totalPaise, participants) {
        const sumWeights = participants.reduce((acc, p) => acc + Number(p.inputValue || 0), 0);
        if (sumWeights <= 0) return null;
        const raw = participants.map((p, idx) => {
            const exact = (totalPaise * Number(p.inputValue || 0)) / sumWeights;
            const floored = Math.floor(exact);
            return { idx, userId: Number(p.userId), inputValue: Number(p.inputValue), sharePaise: floored, frac: exact - floored };
        });
        let rem = totalPaise - raw.reduce((acc, r) => acc + r.sharePaise, 0);
        raw.slice().sort((a, b) => b.frac - a.frac).forEach((item) => {
            if (rem > 0) {
                raw[item.idx].sharePaise += 1;
                rem -= 1;
            }
        });
        return raw.map((r) => ({ userId: r.userId, inputValue: r.inputValue, sharePaise: r.sharePaise }));
    }

    function computeSplitShares(totalAmount, splitMethod, participants) {
        const totalPaise = toP(totalAmount);
        if (totalPaise <= 0) {
            return { error: 'Total amount must be greater than ₹0.', field: 'totalAmount' };
        }
        if (!Array.isArray(participants) || participants.length === 0) {
            return { error: 'Select at least one household member to split with.', field: 'participants' };
        }

        const clean = participants.map((p) => ({
            userId: Number(p.userId),
            inputValue: Number(p.inputValue)
        }));

        if (splitMethod === 'EQUAL') {
            return { splits: makeEqualSplitsPaise(totalPaise, clean.map((p) => p.userId)) };
        }

        if (splitMethod === 'EXACT') {
            let sumPaise = 0;
            const splits = [];
            for (const p of clean) {
                if (!Number.isFinite(p.inputValue) || p.inputValue < 0) {
                    return { error: 'Exact amounts must be zero or positive.', field: 'participants' };
                }
                const sp = toP(p.inputValue);
                sumPaise += sp;
                splits.push({ userId: p.userId, inputValue: fromP(sp), sharePaise: sp });
            }
            if (sumPaise !== totalPaise) {
                return {
                    error: `Exact split amounts (${fmt.currency(fromP(sumPaise))}) must equal total (${fmt.currency(fromP(totalPaise))}).`,
                    field: 'participants'
                };
            }
            return { splits };
        }

        if (splitMethod === 'PERCENTAGE') {
            let sumPct = 0;
            for (const p of clean) {
                if (!Number.isFinite(p.inputValue) || p.inputValue < 0) {
                    return { error: 'Percentages must be zero or positive.', field: 'participants' };
                }
                sumPct += p.inputValue;
            }
            if (Math.abs(sumPct - 100) > 0.01) {
                return {
                    error: `Percentages must add up to 100% (currently ${Number(sumPct.toFixed(2))}%).`,
                    field: 'participants'
                };
            }
            const splits = allocateProportionalPaise(totalPaise, clean);
            return { splits };
        }

        if (splitMethod === 'SHARE' || splitMethod === 'DAYS_STAYED' || splitMethod === 'CUSTOM_USAGE') {
            for (const p of clean) {
                if (!Number.isFinite(p.inputValue) || p.inputValue < 0) {
                    return { error: 'Values must be zero or positive.', field: 'participants' };
                }
            }
            const splits = allocateProportionalPaise(totalPaise, clean);
            if (!splits) {
                return { error: 'At least one participant must have a value greater than 0.', field: 'participants' };
            }
            return { splits };
        }

        return { error: `Unsupported split method: ${splitMethod}`, field: 'splitMethod' };
    }

    function createSeedDb() {
        let nextId = {
            user: 5,
            household: 2,
            member: 5,
            invitation: 2,
            criterion: 3,
            expense: 1,
            split: 1,
            settlement: 1,
            allocation: 1,
            proof: 1,
            notification: 1,
            activity: 1
        };

        const users = [
            { userId: 1, fullName: 'Rohan Kulkarni', email: 'rohan@example.com', phone: '9876543210', passwordHash: 'Pass@123' },
            { userId: 2, fullName: 'Aarav Mehta', email: 'aarav@example.com', phone: '9876543211', passwordHash: 'Pass@123' },
            { userId: 3, fullName: 'Priya Sharma', email: 'priya@example.com', phone: '9876543212', passwordHash: 'Pass@123' },
            { userId: 4, fullName: 'Sneha Patil', email: 'sneha@example.com', phone: '9876543213', passwordHash: 'Pass@123' }
        ];

        const preferences = {
            1: { expenseUpdates: true, settlementReminders: true, budgetAlerts: false },
            2: { expenseUpdates: true, settlementReminders: true, budgetAlerts: true },
            3: { expenseUpdates: true, settlementReminders: true, budgetAlerts: true },
            4: { expenseUpdates: true, settlementReminders: false, budgetAlerts: true }
        };

        const households = [
            {
                householdId: 1,
                householdName: 'Green Nest',
                address: '42 Koregaon Park, Pune',
                currencyCode: 'INR',
                createdBy: 2,
                isActive: true,
                createdAt: '2026-07-01T09:00:00.000Z'
            }
        ];

        const members = [
            { memberId: 1, householdId: 1, userId: 2, role: 'ADMIN', status: 'ACTIVE', joinedAt: '2026-07-01T09:00:00.000Z', leftAt: null },
            { memberId: 2, householdId: 1, userId: 3, role: 'MEMBER', status: 'ACTIVE', joinedAt: '2026-07-01T09:10:00.000Z', leftAt: null },
            { memberId: 3, householdId: 1, userId: 1, role: 'MEMBER', status: 'ACTIVE', joinedAt: '2026-07-01T09:15:00.000Z', leftAt: null },
            { memberId: 4, householdId: 1, userId: 4, role: 'MEMBER', status: 'ACTIVE', joinedAt: '2026-07-01T09:20:00.000Z', leftAt: null }
        ];

        const expiresDate = new Date();
        expiresDate.setDate(expiresDate.getDate() + 7);

        const invitations = [
            {
                invitationId: 1,
                householdId: 1,
                inviteCode: 'GNEST-2026',
                createdBy: 2,
                isActive: true,
                maxUses: 5,
                usedCount: 0,
                createdAt: '2026-12-01T10:00:00.000Z',
                expiresAt: expiresDate.toISOString()
            }
        ];

        const fairnessCriteria = [
            {
                criterionId: 1,
                householdId: 1,
                criterionType: 'DAYS_STAYED',
                criterionName: 'Days Stayed',
                unitLabel: 'days',
                description: 'Share utility bills based on number of days each flatmate stayed this month.',
                createdBy: 2,
                isActive: true
            },
            {
                criterionId: 2,
                householdId: 1,
                criterionType: 'CUSTOM_USAGE',
                criterionName: 'AC Sub-meter Units',
                unitLabel: 'kWh',
                description: 'Split electricity based on bedroom sub-meter readings.',
                createdBy: 2,
                isActive: true
            }
        ];

        const budgets = [
            { householdId: 1, year: 2026, month: 7, budgetAmount: 36000, exceededEventActive: false },
            { householdId: 1, year: 2026, month: 8, budgetAmount: 38000, exceededEventActive: false },
            { householdId: 1, year: 2026, month: 9, budgetAmount: 38000, exceededEventActive: false },
            { householdId: 1, year: 2026, month: 10, budgetAmount: 40000, exceededEventActive: true },
            { householdId: 1, year: 2026, month: 11, budgetAmount: 40000, exceededEventActive: false },
            { householdId: 1, year: 2026, month: 12, budgetAmount: 40000, exceededEventActive: false }
        ];

        const expenses = [];
        const splits = [];
        const settlements = [];
        const allocations = [];
        const proofs = [];
        const activities = [];

        function seedExpense(opts) {
            const expenseId = nextId.expense++;
            const totalPaise = toP(opts.totalAmount);
            const parts = opts.participants || [1, 2, 3, 4].map((uid) => ({ userId: uid, inputValue: 1 }));
            const splitRes = computeSplitShares(opts.totalAmount, opts.splitMethod || 'EQUAL', parts);
            const exp = {
                expenseId,
                householdId: 1,
                expenseType: 'REGULAR',
                parentExpenseId: null,
                description: opts.description,
                category: opts.category,
                totalAmount: fromP(totalPaise),
                paidBy: opts.paidBy,
                createdBy: opts.paidBy,
                expenseDate: opts.expenseDate,
                splitModule: opts.splitModule || 'M2_STANDARD',
                splitMethod: opts.splitMethod || 'EQUAL',
                criterionId: opts.criterionId || null,
                notes: opts.notes || '',
                isDeleted: false,
                createdAt: `${opts.expenseDate}T10:00:00.000Z`,
                updatedAt: `${opts.expenseDate}T10:00:00.000Z`
            };
            expenses.push(exp);

            const createdSplits = splitRes.splits.map((s) => {
                const sp = {
                    splitId: nextId.split++,
                    expenseId,
                    userId: s.userId,
                    inputValue: s.inputValue,
                    shareAmount: fromP(s.sharePaise)
                };
                splits.push(sp);
                return sp;
            });

            if (opts.autoSettle) {
                createdSplits.forEach((sp) => {
                    if (sp.userId !== exp.paidBy && toP(sp.shareAmount) > 0) {
                        const stId = nextId.settlement++;
                        settlements.push({
                            settlementId: stId,
                            householdId: 1,
                            payerId: sp.userId,
                            payeeId: exp.paidBy,
                            amount: sp.shareAmount,
                            paymentMethod: 'UPI',
                            transactionRef: `UTR26${String(stId).padStart(8, '0')}`,
                            paidDate: opts.expenseDate,
                            sourceType: 'MANUAL',
                            payerNotes: 'Settled prior month',
                            status: 'VERIFIED',
                            reviewNote: 'Confirmed',
                            reviewedBy: exp.paidBy,
                            reviewedAt: `${opts.expenseDate}T18:00:00.000Z`,
                            createdAt: `${opts.expenseDate}T12:00:00.000Z`
                        });
                        allocations.push({
                            allocationId: nextId.allocation++,
                            settlementId: stId,
                            splitId: sp.splitId,
                            allocationRole: 'DIRECT',
                            allocatedAmount: sp.shareAmount,
                            status: 'VERIFIED'
                        });
                    }
                });
            }

            return exp;
        }

        // Jul–Nov 2026 historical months (auto-settled so Dec 2026 balances match Figma exactly)
        [
            { d: '2026-07-05', desc: 'Rent', cat: 'RENT', amt: 24000, by: 2 },
            { d: '2026-07-14', desc: 'Groceries & utilities', cat: 'GROCERIES', amt: 8600, by: 3 },
            { d: '2026-08-05', desc: 'Rent', cat: 'RENT', amt: 24000, by: 2 },
            { d: '2026-08-18', desc: 'Monthly groceries', cat: 'GROCERIES', amt: 7400, by: 1 },
            { d: '2026-08-22', desc: 'Electricity & gas', cat: 'ELECTRICITY', amt: 3200, by: 4 },
            { d: '2026-09-03', desc: 'Rent', cat: 'RENT', amt: 24000, by: 2 },
            { d: '2026-09-12', desc: 'Groceries', cat: 'GROCERIES', amt: 5200, by: 3 },
            { d: '2026-09-20', desc: 'Plumbing maintenance', cat: 'MAINTENANCE', amt: 2800, by: 1 },
            { d: '2026-09-25', desc: 'Internet & water', cat: 'INTERNET', amt: 1600, by: 2 },
            { d: '2026-10-02', desc: 'Rent', cat: 'RENT', amt: 24000, by: 2 },
            { d: '2026-10-11', desc: 'Festive groceries', cat: 'GROCERIES', amt: 9800, by: 3 },
            { d: '2026-10-16', desc: 'Gas cylinder & bill', cat: 'GAS', amt: 1950, by: 4 },
            { d: '2026-10-19', desc: 'Electricity bill', cat: 'ELECTRICITY', amt: 3450, by: 1 },
            { d: '2026-10-23', desc: 'Cleaning supplies', cat: 'CLEANING', amt: 2400, by: 3 },
            { d: '2026-11-04', desc: 'Rent', cat: 'RENT', amt: 24000, by: 2 },
            { d: '2026-11-10', desc: 'Groceries', cat: 'GROCERIES', amt: 5900, by: 3 },
            { d: '2026-11-15', desc: 'Electricity & Wi-Fi', cat: 'ELECTRICITY', amt: 3600, by: 1 },
            { d: '2026-11-24', desc: 'Water & supplies', cat: 'WATER', amt: 1500, by: 4 }
        ].forEach((row) => seedExpense({
            description: row.desc,
            category: row.cat,
            totalAmount: row.amt,
            paidBy: row.by,
            expenseDate: row.d,
            autoSettle: true
        }));

        // December 2026 expenses (EXACT Figma match: ₹34,000 total, ₹8,500 equal share)
        seedExpense({ description: 'Rent', category: 'RENT', totalAmount: 24000, paidBy: 2, expenseDate: '2026-12-01', notes: 'December flat rent — Koregaon Park' });
        seedExpense({ description: 'Groceries', category: 'GROCERIES', totalAmount: 4800, paidBy: 3, expenseDate: '2026-12-06', notes: 'Monthly DMart & veggie run' });
        seedExpense({ description: 'Electricity', category: 'ELECTRICITY', totalAmount: 2400, paidBy: 1, expenseDate: '2026-12-12', notes: 'MSEDCL monthly bill' });
        seedExpense({ description: 'Water', category: 'WATER', totalAmount: 600, paidBy: 4, expenseDate: '2026-12-15', notes: 'Drinking water cans & tanker share' });
        seedExpense({ description: 'Internet', category: 'INTERNET', totalAmount: 1000, paidBy: 2, expenseDate: '2026-12-18', notes: 'ACT Fibernet 200 Mbps plan' });
        seedExpense({ description: 'Supplies', category: 'CLEANING', totalAmount: 1200, paidBy: 3, expenseDate: '2026-12-22', notes: 'Dish soap, tissue rolls & floor cleaner' });

        const notifications = [
            {
                notificationId: nextId.notification++,
                userId: 1,
                type: 'SETTLEMENT_PENDING',
                title: 'Settlement due',
                message: 'You owe Aarav ₹6,100 for December.',
                isRead: false,
                createdAt: '2026-12-24T09:00:00+05:30'
            },
            {
                notificationId: nextId.notification++,
                userId: 1,
                type: 'EXPENSE_ADDED',
                title: 'Priya added Supplies',
                message: '₹1,200 was split equally among four flatmates.',
                isRead: false,
                createdAt: '2026-12-22T18:45:00+05:30'
            },
            {
                notificationId: nextId.notification++,
                userId: 1,
                type: 'EXPENSE_ADDED',
                title: 'Aarav added Internet',
                message: '₹1,000 was split equally among four flatmates.',
                isRead: true,
                createdAt: '2026-12-18T10:10:00+05:30'
            },
            {
                notificationId: nextId.notification++,
                userId: 1,
                type: 'BUDGET_EXCEEDED',
                title: 'Budget update',
                message: 'Green Nest has used 85% of its December budget.',
                isRead: true,
                createdAt: '2026-12-18T09:00:00+05:30'
            },
            {
                notificationId: nextId.notification++,
                userId: 2,
                type: 'BUDGET_EXCEEDED',
                title: 'Budget update',
                message: 'Green Nest has used 85% of its December budget.',
                isRead: false,
                createdAt: '2026-12-22T19:00:00+05:30'
            }
        ];

        // Activity trail for December 2026
        [
            { entityType: 'HOUSEHOLD', actorId: 2, desc: 'Created Green Nest household (INR)', at: '2026-07-01T09:00:00+05:30', amt: null },
            { entityType: 'BUDGET', actorId: 2, desc: 'Set December 2026 monthly budget to ₹40,000', at: '2026-12-01T09:15:00+05:30', amt: 40000 },
            { entityType: 'EXPENSE', actorId: 2, desc: 'Added Rent (₹24,000) — Equal split', at: '2026-12-01T10:00:00+05:30', amt: 24000 },
            { entityType: 'INVITATION', actorId: 2, desc: 'Generated invite code GNEST-2026 (max 5 uses)', at: '2026-12-01T10:05:00+05:30', amt: null },
            { entityType: 'EXPENSE', actorId: 3, desc: 'Added Groceries (₹4,800) — Equal split', at: '2026-12-06T11:30:00+05:30', amt: 4800 },
            { entityType: 'EXPENSE', actorId: 1, desc: 'Added Electricity (₹2,400) — Equal split', at: '2026-12-12T15:00:00+05:30', amt: 2400 },
            { entityType: 'EXPENSE', actorId: 4, desc: 'Added Water (₹600) — Equal split', at: '2026-12-15T12:10:00+05:30', amt: 600 },
            { entityType: 'EXPENSE', actorId: 2, desc: 'Added Internet (₹1,000) — Equal split', at: '2026-12-18T10:08:00+05:30', amt: 1000 },
            { entityType: 'EXPENSE', actorId: 3, desc: 'Added Supplies (₹1,200) — Equal split', at: '2026-12-22T18:42:00+05:30', amt: 1200 }
        ].forEach((a) => {
            activities.push({
                activityId: nextId.activity++,
                householdId: 1,
                entityType: a.entityType,
                actorId: a.actorId,
                description: a.desc,
                amount: a.amt,
                createdAt: a.at
            });
        });

        return {
            nextId,
            sessionUserId: null,
            users,
            preferences,
            households,
            members,
            invitations,
            fairnessCriteria,
            budgets,
            expenses,
            splits,
            settlements,
            allocations,
            proofs,
            notifications,
            activities
        };
    }

    function loadDb() {
        let db = storage.readJson(storage.KEYS.MOCK_DB, null);
        if (!db || !Array.isArray(db.users) || !Array.isArray(db.expenses)) {
            db = createSeedDb();
            saveDb(db);
        }
        return db;
    }

    function saveDb(db) {
        storage.writeJson(storage.KEYS.MOCK_DB, db);
    }

    function getUserById(db, userId) {
        return db.users.find((u) => u.userId === Number(userId)) || null;
    }

    function userName(db, userId) {
        const u = getUserById(db, userId);
        return u ? u.fullName : `User ${userId}`;
    }

    function getActiveMembership(db, userId) {
        return db.members.find((m) => m.userId === Number(userId) && m.status === 'ACTIVE') || null;
    }

    function requireAuth(db) {
        if (!db.sessionUserId) return { error: fail('Please log in to continue.', 401) };
        const user = getUserById(db, db.sessionUserId);
        if (!user) return { error: fail('Session expired. Please log in again.', 401) };
        return { user };
    }

    function requireMember(db, householdId) {
        const auth = requireAuth(db);
        if (auth.error) return auth;
        const hId = Number(householdId);
        const household = db.households.find((h) => h.householdId === hId);
        if (!household) return { error: fail('Household not found.', 404) };
        const membership = db.members.find((m) => m.householdId === hId && m.userId === auth.user.userId && m.status === 'ACTIVE');
        if (!membership) return { error: fail('You are not an active member of this household.', 403) };
        return { user: auth.user, household, membership };
    }

    function requireAdmin(db, householdId) {
        const ctx = requireMember(db, householdId);
        if (ctx.error) return ctx;
        if (ctx.membership.role !== 'ADMIN') {
            return { error: fail('Only the household Admin can perform this action.', 403) };
        }
        return ctx;
    }

    function formatAuthUser(db, user) {
        const m = getActiveMembership(db, user.userId);
        let activeHousehold = null;
        if (m) {
            const h = db.households.find((hh) => hh.householdId === m.householdId);
            if (h) {
                activeHousehold = {
                    householdId: h.householdId,
                    householdName: h.householdName,
                    role: m.role
                };
            }
        }
        const pastHouseholds = db.members
            .filter((mm) => mm.userId === user.userId && mm.status !== 'ACTIVE')
            .map((mm) => {
                const hh = db.households.find((x) => x.householdId === mm.householdId);
                return {
                    householdId: mm.householdId,
                    householdName: hh ? hh.householdName : 'Household',
                    role: mm.role,
                    status: mm.status,
                    joinedAt: mm.joinedAt,
                    leftAt: mm.leftAt
                };
            });
        return {
            userId: user.userId,
            fullName: user.fullName,
            email: user.email,
            phone: user.phone || '',
            activeHousehold,
            pastHouseholds
        };
    }

    function logActivity(db, householdId, entityType, actorId, description, amount = null) {
        db.activities.push({
            activityId: db.nextId.activity++,
            householdId: Number(householdId),
            entityType,
            actorId: Number(actorId),
            description,
            amount: amount === null ? null : Number(amount),
            createdAt: new Date().toISOString()
        });
    }

    function notify(db, userId, type, title, message) {
        db.notifications.push({
            notificationId: db.nextId.notification++,
            userId: Number(userId),
            type,
            title,
            message,
            isRead: false,
            createdAt: new Date().toISOString()
        });
    }

    function notifyHousehold(db, householdId, excludeUserId, type, title, message) {
        db.members
            .filter((m) => m.householdId === Number(householdId) && m.status === 'ACTIVE' && m.userId !== Number(excludeUserId))
            .forEach((m) => notify(db, m.userId, type, title, message));
    }

    function getAllocationStatsForSplit(db, splitId) {
        const rel = db.allocations.filter((a) => a.splitId === Number(splitId));
        let verifiedPaise = 0;
        let unverifiedPaise = 0;
        let hasLocking = false;
        rel.forEach((a) => {
            if (a.status === 'VERIFIED') {
                verifiedPaise += toP(a.allocatedAmount);
                hasLocking = true;
            } else if (a.status === 'PENDING' || a.status === 'AWAITING_PROOF') {
                unverifiedPaise += toP(a.allocatedAmount);
                hasLocking = true;
            }
        });
        return { verifiedPaise, unverifiedPaise, hasLocking };
    }

    function effectiveMonthForExpense(db, expense) {
        if (expense.expenseType === 'ADJUSTMENT' && expense.parentExpenseId) {
            const parent = db.expenses.find((e) => e.expenseId === expense.parentExpenseId);
            if (parent) {
                const [y, m] = parent.expenseDate.split('-').map(Number);
                return { year: y, month: m };
            }
        }
        const [y, m] = expense.expenseDate.split('-').map(Number);
        return { year: y, month: m };
    }

    function computeBudgetSummary(db, householdId, year, month) {
        const hId = Number(householdId);
        const y = Number(year);
        const m = Number(month);
        const record = db.budgets.find((b) => b.householdId === hId && b.year === y && b.month === m);
        const budgetPaise = record ? toP(record.budgetAmount) : 0;

        let spentPaise = 0;
        db.expenses.forEach((e) => {
            if (e.householdId !== hId || e.isDeleted) return;
            const em = effectiveMonthForExpense(db, e);
            if (em.year === y && em.month === m) {
                spentPaise += toP(e.totalAmount);
            }
        });

        const remainingPaise = budgetPaise > 0 ? Math.max(0, budgetPaise - spentPaise) : 0;
        const exceededPaise = budgetPaise > 0 ? Math.max(0, spentPaise - budgetPaise) : 0;
        const utilizationPercent = budgetPaise > 0 ? Math.round((spentPaise / budgetPaise) * 100) : 0;
        const isExceeded = budgetPaise > 0 && spentPaise > budgetPaise;

        return {
            year: y,
            month: m,
            budgetAmount: fromP(budgetPaise),
            totalSpent: fromP(spentPaise),
            remainingAmount: fromP(remainingPaise),
            exceededAmount: fromP(exceededPaise),
            utilizationPercent,
            isExceeded,
            hasBudget: Boolean(record)
        };
    }

    function evaluateBudgetAlert(db, householdId, year, month) {
        const hId = Number(householdId);
        const y = Number(year);
        const m = Number(month);
        let record = db.budgets.find((b) => b.householdId === hId && b.year === y && b.month === m);
        const summary = computeBudgetSummary(db, hId, y, m);
        let triggered = false;
        if (record) {
            if (summary.isExceeded && !record.exceededEventActive) {
                record.exceededEventActive = true;
                triggered = true;
                notifyHousehold(
                    db,
                    hId,
                    0,
                    'BUDGET_EXCEEDED',
                    'Monthly budget exceeded',
                    `${fmt.monthLabel(y, m)} spending (${fmt.currency(summary.totalSpent)}) exceeded the ${fmt.currency(summary.budgetAmount)} limit.`
                );
            } else if (!summary.isExceeded && record.exceededEventActive) {
                record.exceededEventActive = false;
            }
        }
        return {
            budgetAmount: summary.budgetAmount,
            totalSpent: summary.totalSpent,
            exceeded: summary.isExceeded,
            budgetAlertTriggered: triggered
        };
    }

    function computeObligations(db, householdId) {
        const hId = Number(householdId);
        const activeExpenses = db.expenses.filter((e) => e.householdId === hId && !e.isDeleted);
        const expMap = new Map(activeExpenses.map((e) => [e.expenseId, e]));

        const openSplits = [];
        const rawPairMap = new Map(); // debtor->creditor verified outstanding
        const pendingPairMap = new Map(); // debtor->creditor pending verification

        db.splits.forEach((sp) => {
            const exp = expMap.get(sp.expenseId);
            if (!exp) return;
            const debtorId = sp.userId;
            const creditorId = exp.paidBy;
            if (debtorId === creditorId) return;

            const origPaise = toP(sp.shareAmount);
            const { verifiedPaise, unverifiedPaise } = getAllocationStatsForSplit(db, sp.splitId);
            const officialPaise = origPaise - verifiedPaise;
            const availPaise = origPaise - verifiedPaise - unverifiedPaise;

            if (officialPaise > 0) {
                openSplits.push({
                    splitId: sp.splitId,
                    expenseId: exp.expenseId,
                    description: exp.description,
                    category: exp.category,
                    expenseDate: exp.expenseDate,
                    expenseType: exp.expenseType,
                    debtorUserId: debtorId,
                    debtorName: userName(db, debtorId),
                    creditorUserId: creditorId,
                    creditorName: userName(db, creditorId),
                    originalShare: fromP(origPaise),
                    verifiedAllocated: fromP(verifiedPaise),
                    unverifiedAllocated: fromP(unverifiedPaise),
                    remainingAvailableToAllocate: fromP(Math.max(0, availPaise)),
                    officialOutstanding: fromP(officialPaise)
                });

                const key = `${debtorId}->${creditorId}`;
                rawPairMap.set(key, (rawPairMap.get(key) || 0) + officialPaise);
                if (unverifiedPaise > 0) {
                    pendingPairMap.set(key, (pendingPairMap.get(key) || 0) + unverifiedPaise);
                }
            }
        });

        // Net pairwise summary (showing direct net direction between any pair of users)
        const netPairSeen = new Set();
        const pairwiseSummary = [];
        const rawTransfers = [];

        rawPairMap.forEach((paise, key) => {
            const [fromId, toId] = key.split('->').map(Number);
            rawTransfers.push({
                fromUserId: fromId,
                fromName: userName(db, fromId),
                toUserId: toId,
                toName: userName(db, toId),
                amount: fromP(paise)
            });

            const pairKey = fromId < toId ? `${fromId}-${toId}` : `${toId}-${fromId}`;
            if (netPairSeen.has(pairKey)) return;
            netPairSeen.add(pairKey);

            const forward = rawPairMap.get(`${fromId}->${toId}`) || 0;
            const reverse = rawPairMap.get(`${toId}->${fromId}`) || 0;
            const diff = forward - reverse;
            if (diff > 0) {
                pairwiseSummary.push({
                    fromUserId: fromId,
                    fromName: userName(db, fromId),
                    toUserId: toId,
                    toName: userName(db, toId),
                    verifiedOutstanding: fromP(diff),
                    pendingVerification: fromP(pendingPairMap.get(`${fromId}->${toId}`) || 0)
                });
            } else if (diff < 0) {
                pairwiseSummary.push({
                    fromUserId: toId,
                    fromName: userName(db, toId),
                    toUserId: fromId,
                    toName: userName(db, fromId),
                    verifiedOutstanding: fromP(-diff),
                    pendingVerification: fromP(pendingPairMap.get(`${toId}->${fromId}`) || 0)
                });
            }
        });

        // Per-user net balance (creditor positive, debtor negative)
        const netBalancePaise = new Map();
        db.members
            .filter((m) => m.householdId === hId && m.status === 'ACTIVE')
            .forEach((m) => netBalancePaise.set(m.userId, 0));

        openSplits.forEach((os) => {
            const p = toP(os.officialOutstanding);
            netBalancePaise.set(os.debtorUserId, (netBalancePaise.get(os.debtorUserId) || 0) - p);
            netBalancePaise.set(os.creditorUserId, (netBalancePaise.get(os.creditorUserId) || 0) + p);
        });

        return { openSplits, pairwiseSummary, rawTransfers, netBalancePaise };
    }

    function computeOptimization(db, householdId) {
        const { openSplits, rawTransfers, netBalancePaise } = computeObligations(db, householdId);

        let sum = 0;
        const creditors = [];
        const debtors = [];
        netBalancePaise.forEach((paise, uid) => {
            sum += paise;
            if (paise > 0) creditors.push({ userId: uid, paise });
            else if (paise < 0) debtors.push({ userId: uid, paise: -paise });
        });

        const zeroSumVerified = sum === 0;
        const optimizedTransfers = [];

        // Track remaining allocatable open splits per debtor/creditor for offset suggestions
        const debtorPool = openSplits
            .filter((os) => toP(os.remainingAvailableToAllocate) > 0)
            .map((os) => ({ ...os, remPaise: toP(os.remainingAvailableToAllocate) }));

        while (creditors.length > 0 && debtors.length > 0) {
            creditors.sort((a, b) => b.paise - a.paise);
            debtors.sort((a, b) => b.paise - a.paise);
            const cred = creditors[0];
            const debt = debtors[0];
            const amtPaise = Math.min(cred.paise, debt.paise);

            const suggestedAllocations = [];
            let directNeed = amtPaise;

            // Prefer DIRECT splits between debtor -> creditor first
            debtorPool.forEach((s) => {
                if (directNeed <= 0 || s.remPaise <= 0) return;
                if (s.debtorUserId === debt.userId && s.creditorUserId === cred.userId) {
                    const take = Math.min(directNeed, s.remPaise);
                    suggestedAllocations.push({
                        splitId: s.splitId,
                        allocationRole: 'DIRECT',
                        allocatedAmount: fromP(take)
                    });
                    s.remPaise -= take;
                    directNeed -= take;
                }
            });

            // Remaining offset amount uses DEBTOR_OFFSET + CREDITOR_OFFSET
            if (directNeed > 0) {
                let dNeed = directNeed;
                debtorPool.forEach((s) => {
                    if (dNeed <= 0 || s.remPaise <= 0) return;
                    if (s.debtorUserId === debt.userId) {
                        const take = Math.min(dNeed, s.remPaise);
                        suggestedAllocations.push({
                            splitId: s.splitId,
                            allocationRole: 'DEBTOR_OFFSET',
                            allocatedAmount: fromP(take)
                        });
                        s.remPaise -= take;
                        dNeed -= take;
                    }
                });
                let cNeed = directNeed;
                debtorPool.forEach((s) => {
                    if (cNeed <= 0 || s.remPaise <= 0) return;
                    if (s.creditorUserId === cred.userId) {
                        const take = Math.min(cNeed, s.remPaise);
                        suggestedAllocations.push({
                            splitId: s.splitId,
                            allocationRole: 'CREDITOR_OFFSET',
                            allocatedAmount: fromP(take)
                        });
                        s.remPaise -= take;
                        cNeed -= take;
                    }
                });
            }

            optimizedTransfers.push({
                fromUserId: debt.userId,
                fromName: userName(db, debt.userId),
                toUserId: cred.userId,
                toName: userName(db, cred.userId),
                suggestedAmount: fromP(amtPaise),
                suggestedAllocations
            });

            cred.paise -= amtPaise;
            debt.paise -= amtPaise;
            if (cred.paise === 0) creditors.shift();
            if (debt.paise === 0) debtors.shift();
        }

        const rawCount = rawTransfers.length;
        const optCount = optimizedTransfers.length;

        return {
            algorithm: 'GREEDY_MIN_CASH_FLOW_MAX_HEAP',
            zeroSumVerified,
            rawTransactionCount: rawCount,
            optimizedTransactionCount: optCount,
            transactionsSaved: Math.max(0, rawCount - optCount),
            heuristicNote: 'Greedy PriorityQueue heuristic runs in O(n log n) and guarantees at most n - 1 transfers, though exact global minimum is NP-hard and not guaranteed in all cases.',
            rawTransfers,
            optimizedTransfers
        };
    }

    function enrichExpense(db, exp, viewerId) {
        const expSplits = db.splits.filter((s) => s.expenseId === exp.expenseId).map((sp) => {
            const { verifiedPaise, unverifiedPaise } = getAllocationStatsForSplit(db, sp.splitId);
            const origPaise = toP(sp.shareAmount);
            const remPaise = Math.max(0, origPaise - verifiedPaise);
            let settlementFlag = 'UNSETTLED';
            if (sp.userId === exp.paidBy) settlementFlag = 'SELF_PAID';
            else if (remPaise === 0) settlementFlag = 'SETTLED';
            else if (verifiedPaise > 0 || unverifiedPaise > 0) settlementFlag = 'PARTIAL';

            return {
                splitId: sp.splitId,
                userId: sp.userId,
                fullName: userName(db, sp.userId),
                inputValue: sp.inputValue,
                shareAmount: sp.shareAmount,
                verifiedAllocated: fromP(verifiedPaise),
                unverifiedAllocated: fromP(unverifiedPaise),
                remainingDue: fromP(remPaise),
                settlementFlag
            };
        });

        const hasLockedAllocation = expSplits.some((s) => toP(s.verifiedAllocated) > 0 || toP(s.unverifiedAllocated) > 0);
        const isCreator = Number(viewerId) === exp.createdBy;
        const adjustments = db.expenses
            .filter((e) => e.parentExpenseId === exp.expenseId && !e.isDeleted)
            .map((a) => ({
                expenseId: a.expenseId,
                description: a.description,
                totalAmount: a.totalAmount,
                expenseDate: a.expenseDate,
                splitMethod: a.splitMethod,
                notes: a.notes
            }));

        const lockReason = exp.isDeleted
            ? 'This expense has been deleted.'
            : hasLockedAllocation
                ? 'One or more splits have pending, awaiting-proof, or verified settlement allocations. Record an Adjustment instead.'
                : !isCreator
                    ? 'Only the member who recorded this expense can edit or delete it.'
                    : '';

        const criterion = exp.criterionId
            ? db.fairnessCriteria.find((cr) => cr.criterionId === exp.criterionId)
            : null;

        return {
            expenseId: exp.expenseId,
            householdId: exp.householdId,
            expenseType: exp.expenseType,
            parentExpenseId: exp.parentExpenseId,
            description: exp.description,
            category: exp.category,
            totalAmount: exp.totalAmount,
            paidBy: exp.paidBy,
            paidByName: userName(db, exp.paidBy),
            createdBy: exp.createdBy,
            createdByName: userName(db, exp.createdBy),
            expenseDate: exp.expenseDate,
            splitModule: exp.splitModule,
            splitMethod: exp.splitMethod,
            criterionId: exp.criterionId,
            criterionName: criterion ? criterion.criterionName : null,
            unitLabel: criterion ? criterion.unitLabel : null,
            notes: exp.notes || '',
            isDeleted: exp.isDeleted,
            createdAt: exp.createdAt,
            splits: expSplits,
            adjustments,
            canEdit: isCreator && !hasLockedAllocation && !exp.isDeleted,
            canDelete: isCreator && !hasLockedAllocation && !exp.isDeleted,
            canAdjust: isCreator && !exp.isDeleted && exp.expenseType === 'REGULAR',
            lockReason
        };
    }

    function enrichSettlement(db, st) {
        const stAllocs = db.allocations
            .filter((a) => a.settlementId === st.settlementId)
            .map((a) => {
                const sp = db.splits.find((s) => s.splitId === a.splitId);
                const exp = sp ? db.expenses.find((e) => e.expenseId === sp.expenseId) : null;
                return {
                    ...a,
                    expenseId: exp ? exp.expenseId : null,
                    expenseDescription: exp ? exp.description : 'Expense'
                };
            });
        const stProofs = db.proofs
            .filter((p) => p.settlementId === st.settlementId)
            .sort((a, b) => b.versionNo - a.versionNo);
        return {
            ...st,
            payerName: userName(db, st.payerId),
            payeeName: userName(db, st.payeeId),
            reviewedByName: st.reviewedBy ? userName(db, st.reviewedBy) : null,
            allocations: stAllocs,
            proofs: stProofs,
            latestProofStatus: stProofs[0] ? stProofs[0].reviewStatus : null
        };
    }

    function userHasUnsettledDuesOrPending(db, householdId, userId) {
        const uid = Number(userId);
        const obs = computeObligations(db, householdId);
        const netPaise = obs.netBalancePaise.get(uid) || 0;
        const hasPending = db.settlements.some((s) =>
            s.householdId === Number(householdId)
            && (s.payerId === uid || s.payeeId === uid)
            && (s.status === 'AWAITING_PROOF' || s.status === 'PENDING')
        );
        return netPaise !== 0 || hasPending;
    }

    return Object.freeze({
        // ====================================================================
        // AUTH
        // ====================================================================
        register(body = {}) {
            const db = loadDb();
            const fullName = String(body.fullName || '').trim();
            const email = String(body.email || '').trim().toLowerCase();
            const phone = String(body.phone || '').trim();
            const password = String(body.password || '');

            if (fullName.length < 2) return fail('Full name must be at least 2 characters.', 400);
            if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return fail('Please enter a valid email address.', 400);
            const pwCheck = fmt.validatePassword(password);
            if (!pwCheck.valid) {
                return fail('Validation failed', 400, [{ field: 'password', code: 'WEAK_PASSWORD', message: pwCheck.message }]);
            }
            if (db.users.some((u) => u.email.toLowerCase() === email)) {
                return fail('An account with this email already exists.', 409, [{ field: 'email', code: 'DUPLICATE_EMAIL', message: 'Email already registered.' }]);
            }

            const newUser = {
                userId: db.nextId.user++,
                fullName,
                email,
                phone,
                passwordHash: password
            };
            db.users.push(newUser);
            db.preferences[newUser.userId] = { expenseUpdates: true, settlementReminders: true, budgetAlerts: true };
            saveDb(db);

            return ok(
                { userId: newUser.userId, fullName: newUser.fullName, email: newUser.email, activeHousehold: null },
                'Account created successfully! Please log in.',
                201
            );
        },

        login(body = {}) {
            const db = loadDb();
            const email = String(body.email || '').trim().toLowerCase();
            const password = String(body.password || '');
            const user = db.users.find((u) => u.email.toLowerCase() === email);
            if (!user || user.passwordHash !== password) {
                return fail('Invalid email or password.', 401);
            }
            db.sessionUserId = user.userId;
            saveDb(db);
            return ok(formatAuthUser(db, user), 'Logged in successfully.');
        },

        logout() {
            const db = loadDb();
            db.sessionUserId = null;
            saveDb(db);
            return ok(null, 'Logged out.');
        },

        me() {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            return ok(formatAuthUser(db, auth.user));
        },

        // ====================================================================
        // M1 — HOUSEHOLDS, MEMBERS, INVITATIONS, ADMIN TRANSFER
        // ====================================================================
        createHousehold(body = {}) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            if (getActiveMembership(db, auth.user.userId)) {
                return fail('You already belong to an active household.', 409);
            }
            const name = String(body.householdName || '').trim();
            const address = String(body.address || '').trim();
            if (name.length < 2) return fail('Household name must be at least 2 characters.', 400);

            const householdId = db.nextId.household++;
            const hh = {
                householdId,
                householdName: name,
                address,
                currencyCode: 'INR',
                createdBy: auth.user.userId,
                isActive: true,
                createdAt: new Date().toISOString()
            };
            db.households.push(hh);
            db.members.push({
                memberId: db.nextId.member++,
                householdId,
                userId: auth.user.userId,
                role: 'ADMIN',
                status: 'ACTIVE',
                joinedAt: new Date().toISOString(),
                leftAt: null
            });
            db.fairnessCriteria.push({
                criterionId: db.nextId.criterion++,
                householdId,
                criterionType: 'DAYS_STAYED',
                criterionName: 'Days Stayed',
                unitLabel: 'days',
                description: 'Default fairness criterion based on days stayed.',
                createdBy: auth.user.userId,
                isActive: true
            });
            logActivity(db, householdId, 'HOUSEHOLD', auth.user.userId, `Created household "${name}"`);
            saveDb(db);

            return ok({ householdId, householdName: name, address, currencyCode: 'INR', myRole: 'ADMIN' }, 'Household created.', 201);
        },

        joinHousehold(body = {}) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            if (getActiveMembership(db, auth.user.userId)) {
                return fail('You already belong to an active household.', 409);
            }
            const code = String(body.inviteCode || '').trim().toUpperCase();
            if (!code) return fail('Please enter an invite code.', 400);

            const inv = db.invitations.find((i) => i.inviteCode.toUpperCase() === code);
            if (!inv) return fail('Invite code not found.', 404);
            if (!inv.isActive) return fail('This invite code has been revoked.', 409);
            if (inv.expiresAt && new Date(inv.expiresAt).getTime() < Date.now()) {
                return fail('This invite code has expired.', 409);
            }
            if (inv.maxUses && inv.usedCount >= inv.maxUses) {
                return fail('This invite code has reached its usage limit.', 409);
            }
            const hh = db.households.find((h) => h.householdId === inv.householdId && h.isActive);
            if (!hh) return fail('Household is no longer active.', 404);

            inv.usedCount += 1;
            db.members.push({
                memberId: db.nextId.member++,
                householdId: hh.householdId,
                userId: auth.user.userId,
                role: 'MEMBER',
                status: 'ACTIVE',
                joinedAt: new Date().toISOString(),
                leftAt: null
            });
            logActivity(db, hh.householdId, 'MEMBER', auth.user.userId, `${auth.user.fullName} joined via invite code ${inv.inviteCode}`);
            saveDb(db);

            return ok({ householdId: hh.householdId, householdName: hh.householdName, myRole: 'MEMBER' }, `Joined ${hh.householdName}!`);
        },

        getHousehold(householdId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const memberCount = db.members.filter((m) => m.householdId === ctx.household.householdId && m.status === 'ACTIVE').length;
            return ok({
                householdId: ctx.household.householdId,
                householdName: ctx.household.householdName,
                address: ctx.household.address || '',
                currencyCode: ctx.household.currencyCode,
                createdBy: ctx.household.createdBy,
                memberCount,
                myRole: ctx.membership.role,
                isActive: ctx.household.isActive
            });
        },

        updateHousehold(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const name = String(body.householdName || '').trim();
            if (name.length < 2) return fail('Household name must be at least 2 characters.', 400);
            ctx.household.householdName = name;
            ctx.household.address = String(body.address || '').trim();
            logActivity(db, ctx.household.householdId, 'HOUSEHOLD', ctx.user.userId, `Updated household details to "${name}"`);
            saveDb(db);
            return this.getHousehold(householdId);
        },

        listMembers(householdId, params = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const hId = ctx.household.householdId;
            const obs = computeObligations(db, hId);
            const activeOnly = Boolean(params && params.activeOnly === 'true');
            const list = db.members
                .filter((m) => m.householdId === hId && (activeOnly ? m.status === 'ACTIVE' : true))
                .map((m) => {
                    const u = getUserById(db, m.userId);
                    const userOwesPaise = obs.openSplits.filter((s) => s.debtorUserId === m.userId).reduce((acc, s) => acc + toP(s.officialOutstanding), 0);
                    const owedToUserPaise = obs.openSplits.filter((s) => s.creditorUserId === m.userId).reduce((acc, s) => acc + toP(s.officialOutstanding), 0);
                    const pendingCnt = db.settlements.filter((s) => s.householdId === hId && (s.payerId === m.userId || s.payeeId === m.userId) && (s.status === 'AWAITING_PROOF' || s.status === 'PENDING')).length;
                    const isSettled = m.status !== 'ACTIVE' || (userOwesPaise === 0 && owedToUserPaise === 0 && pendingCnt === 0);
                    return {
                        memberId: m.memberId,
                        userId: m.userId,
                        fullName: u ? u.fullName : 'Former Member',
                        email: u ? u.email : '',
                        role: m.role,
                        status: m.status,
                        joinedAt: m.joinedAt,
                        leftAt: m.leftAt,
                        userOwes: fromP(userOwesPaise),
                        owedToUser: fromP(owedToUserPaise),
                        netBalance: fromP(owedToUserPaise - userOwesPaise),
                        pendingSettlementCount: pendingCnt,
                        isSettled
                    };
                });
            list.sort((a, b) => (a.status === 'ACTIVE' ? -1 : 1) - (b.status === 'ACTIVE' ? -1 : 1) || (a.role === 'ADMIN' ? -1 : 1) - (b.role === 'ADMIN' ? -1 : 1) || a.fullName.localeCompare(b.fullName));
            return ok(list);
        },

        addMember(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const email = String(body.email || '').trim().toLowerCase();
            if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return fail('Please enter a valid email address.', 400);
            const target = db.users.find((u) => u.email.toLowerCase() === email);
            if (!target) return fail('No registered user found with that email. Share an invite code instead.', 404);
            const existing = getActiveMembership(db, target.userId);
            if (existing) {
                return fail(`${target.fullName} is already an active member of a household.`, 409);
            }
            const member = {
                memberId: db.nextId.member++,
                householdId: ctx.household.householdId,
                userId: target.userId,
                role: 'MEMBER',
                status: 'ACTIVE',
                joinedAt: new Date().toISOString(),
                leftAt: null
            };
            db.members.push(member);
            logActivity(db, ctx.household.householdId, 'MEMBER', ctx.user.userId, `Added ${target.fullName} (${target.email}) to household`);
            saveDb(db);
            return ok({ ...member, fullName: target.fullName, email: target.email }, `${target.fullName} added to household.`, 201);
        },

        removeMember(householdId, userId) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const targetId = Number(userId);
            const m = db.members.find((mm) => mm.householdId === ctx.household.householdId && mm.userId === targetId && mm.status === 'ACTIVE');
            if (!m) return fail('Active member not found.', 404);
            if (m.role === 'ADMIN') return fail('Cannot remove the household Admin. Transfer admin role first.', 409);
            const obs = computeObligations(db, ctx.household.householdId);
            const owesPaise = obs.openSplits.filter((s) => s.debtorUserId === targetId).reduce((acc, s) => acc + toP(s.officialOutstanding), 0);
            const owedPaise = obs.openSplits.filter((s) => s.creditorUserId === targetId).reduce((acc, s) => acc + toP(s.officialOutstanding), 0);
            const pendingCnt = db.settlements.filter((s) => s.householdId === ctx.household.householdId && (s.payerId === targetId || s.payeeId === targetId) && (s.status === 'AWAITING_PROOF' || s.status === 'PENDING')).length;
            if (owesPaise > 0 || owedPaise > 0 || pendingCnt > 0) {
                const reasons = [];
                if (owesPaise > 0) reasons.push(`still owe ${fmt.currency(fromP(owesPaise))}`);
                if (owedPaise > 0) reasons.push(`are owed ${fmt.currency(fromP(owedPaise))}`);
                if (pendingCnt > 0) reasons.push(`have ${pendingCnt} pending settlement(s)`);
                return fail(`Cannot remove ${userName(db, targetId)} while they ${reasons.join(' and ')}. All dues must be cleared before removal.`, 409, [
                    { field: 'userId', code: 'UNSETTLED_DUES', message: 'Settle all balances first.' }
                ]);
            }
            m.status = 'REMOVED';
            m.leftAt = new Date().toISOString();
            logActivity(db, ctx.household.householdId, 'MEMBER', ctx.user.userId, `Removed ${userName(db, targetId)} from household`);
            saveDb(db);
            return ok({ userId: targetId, status: 'REMOVED' }, 'Member removed.');
        },

        transferAdmin(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const newAdminId = Number(body.newAdminUserId);
            if (newAdminId === ctx.user.userId) return fail('You are already the Admin.', 400);
            const target = db.members.find((mm) => mm.householdId === ctx.household.householdId && mm.userId === newAdminId && mm.status === 'ACTIVE');
            if (!target) return fail('Selected user is not an active member.', 404);

            ctx.membership.role = 'MEMBER';
            target.role = 'ADMIN';
            notify(db, newAdminId, 'ADMIN_TRANSFERRED', 'You are now Admin', `${ctx.user.fullName} transferred Admin role of ${ctx.household.householdName} to you.`);
            logActivity(db, ctx.household.householdId, 'MEMBER', ctx.user.userId, `Transferred Admin role to ${userName(db, newAdminId)}`);
            saveDb(db);
            return ok({ previousAdminUserId: ctx.user.userId, newAdminUserId: newAdminId }, `Admin role transferred to ${userName(db, newAdminId)}.`);
        },

        leaveHousehold(householdId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const activeMembers = db.members.filter((m) => m.householdId === ctx.household.householdId && m.status === 'ACTIVE');

            if (ctx.membership.role === 'ADMIN' && activeMembers.length > 1) {
                return fail('Transfer the Admin role to another member before leaving.', 409, [
                    { field: 'role', code: 'ADMIN_TRANSFER_REQUIRED', message: 'Admin must transfer role before leaving.' }
                ]);
            }
            if (userHasUnsettledDuesOrPending(db, ctx.household.householdId, ctx.user.userId)) {
                return fail('Settle all open balances and pending payments before leaving.', 409, [
                    { field: 'balance', code: 'UNSETTLED_DUES', message: 'Unsettled dues remain.' }
                ]);
            }

            ctx.membership.status = 'LEFT';
            ctx.membership.leftAt = new Date().toISOString();
            let archived = false;
            if (activeMembers.length === 1) {
                ctx.household.isActive = false;
                archived = true;
            }
            logActivity(db, ctx.household.householdId, 'MEMBER', ctx.user.userId, `${ctx.user.fullName} left the household`);
            saveDb(db);
            return ok({ userId: ctx.user.userId, status: 'LEFT', householdArchived: archived }, 'You left the household.');
        },

        createInvitation(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const maxUses = body.maxUses ? Math.max(1, Math.min(50, Number(body.maxUses))) : 5;
            const days = body.expiresInDays ? Math.max(1, Math.min(90, Number(body.expiresInDays))) : 7;
            const exp = new Date();
            exp.setDate(exp.getDate() + days);

            const prefix = ctx.household.householdName.replace(/[^A-Za-z]/g, '').slice(0, 4).toUpperCase() || 'HOME';
            const rand = Math.random().toString(36).slice(2, 6).toUpperCase();
            const inv = {
                invitationId: db.nextId.invitation++,
                householdId: ctx.household.householdId,
                inviteCode: `${prefix}-${rand}`,
                createdBy: ctx.user.userId,
                isActive: true,
                maxUses,
                usedCount: 0,
                createdAt: new Date().toISOString(),
                expiresAt: exp.toISOString()
            };
            db.invitations.unshift(inv);
            logActivity(db, ctx.household.householdId, 'INVITATION', ctx.user.userId, `Created invite code ${inv.inviteCode} (max ${maxUses} uses, expires in ${days}d)`);
            saveDb(db);
            return ok(inv, 'Invitation code generated.', 201);
        },

        listInvitations(householdId) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const list = db.invitations
                .filter((i) => i.householdId === ctx.household.householdId)
                .sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));
            return ok(list);
        },

        revokeInvitation(householdId, invitationId) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const inv = db.invitations.find((i) => i.householdId === ctx.household.householdId && i.invitationId === Number(invitationId));
            if (!inv) return fail('Invitation not found.', 404);
            inv.isActive = false;
            logActivity(db, ctx.household.householdId, 'INVITATION', ctx.user.userId, `Revoked invite code ${inv.inviteCode}`);
            saveDb(db);
            return ok({ invitationId: inv.invitationId, isActive: false }, 'Invitation revoked.');
        },

        // ====================================================================
        // M2 & M3 — FAIRNESS CRITERIA, EXPENSES, SPLITS & ADJUSTMENTS
        // ====================================================================
        listFairnessCriteria(householdId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            return ok(db.fairnessCriteria.filter((cr) => cr.householdId === ctx.household.householdId && cr.isActive));
        },

        createFairnessCriterion(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const type = body.criterionType === 'DAYS_STAYED' ? 'DAYS_STAYED' : 'CUSTOM_USAGE';
            const name = String(body.criterionName || '').trim();
            const unit = String(body.unitLabel || '').trim();
            if (!name || !unit) return fail('Criterion name and unit label are required.', 400);
            const cr = {
                criterionId: db.nextId.criterion++,
                householdId: ctx.household.householdId,
                criterionType: type,
                criterionName: name,
                unitLabel: unit,
                description: String(body.description || '').trim(),
                createdBy: ctx.user.userId,
                isActive: true
            };
            db.fairnessCriteria.push(cr);
            logActivity(db, ctx.household.householdId, 'EXPENSE', ctx.user.userId, `Added fairness criterion "${name}" (${unit})`);
            saveDb(db);
            return ok(cr, 'Fairness criterion created.', 201);
        },

        previewSplit(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const calc = computeSplitShares(body.totalAmount, body.splitMethod || 'EQUAL', body.participants || []);
            if (calc.error) return fail(calc.error, 400, [{ field: calc.field, code: 'INVALID_SPLIT', message: calc.error }]);
            return ok({
                totalAmount: fromP(toP(body.totalAmount)),
                splitMethod: body.splitMethod,
                splits: calc.splits.map((s) => ({
                    userId: s.userId,
                    fullName: userName(db, s.userId),
                    inputValue: s.inputValue,
                    shareAmount: fromP(s.sharePaise)
                }))
            });
        },

        createExpense(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const isFairness = c.SPLIT_METHODS.M3_FAIRNESS.includes(body.splitMethod);
            return createExpenseInternal(db, ctx, body, isFairness ? 'M3_FAIRNESS' : 'M2_STANDARD');
        },

        createFairnessExpense(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            return createExpenseInternal(db, ctx, body, 'M3_FAIRNESS');
        },

        listExpenses(householdId, params = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const hId = ctx.household.householdId;
            let list = db.expenses.filter((e) => e.householdId === hId);

            if (params.includeDeleted !== 'true') {
                list = list.filter((e) => !e.isDeleted);
            }
            if (params.year && params.month) {
                const y = Number(params.year);
                const m = Number(params.month);
                list = list.filter((e) => {
                    const em = effectiveMonthForExpense(db, e);
                    return em.year === y && em.month === m;
                });
            }
            if (params.category) list = list.filter((e) => e.category === params.category);
            if (params.splitModule) list = list.filter((e) => e.splitModule === params.splitModule);
            if (params.paidBy) list = list.filter((e) => e.paidBy === Number(params.paidBy));

            list.sort((a, b) => b.expenseDate.localeCompare(a.expenseDate) || b.expenseId - a.expenseId);

            const page = Math.max(1, Number(params.page || 1));
            const size = params.size ? Math.max(1, Number(params.size)) : list.length || 50;
            const start = (page - 1) * size;
            const items = list.slice(start, start + size).map((e) => enrichExpense(db, e, ctx.user.userId));

            return ok(items);
        },

        getExpense(householdId, expenseId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const exp = db.expenses.find((e) => e.householdId === ctx.household.householdId && e.expenseId === Number(expenseId));
            if (!exp) return fail('Expense not found.', 404);
            return ok(enrichExpense(db, exp, ctx.user.userId));
        },

        updateExpense(householdId, expenseId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const exp = db.expenses.find((e) => e.householdId === ctx.household.householdId && e.expenseId === Number(expenseId));
            if (!exp || exp.isDeleted) return fail('Expense not found.', 404);
            if (exp.createdBy !== ctx.user.userId) return fail('Only the expense creator can edit it.', 403);

            const existingSplits = db.splits.filter((s) => s.expenseId === exp.expenseId);
            if (existingSplits.some((s) => getAllocationStatsForSplit(db, s.splitId).hasLocking)) {
                return fail('Cannot edit an expense with pending, awaiting-proof, or verified settlement allocations. Add an adjustment instead.', 409);
            }

            const desc = String(body.description || '').trim();
            if (!desc) return fail('Expense description is required.', 400);
            const calc = computeSplitShares(body.totalAmount, body.splitMethod || exp.splitMethod, body.participants || []);
            if (calc.error) return fail(calc.error, 400, [{ field: calc.field, code: 'INVALID_SPLIT', message: calc.error }]);

            exp.description = desc;
            exp.category = body.category || exp.category;
            exp.totalAmount = fromP(toP(body.totalAmount));
            exp.paidBy = Number(body.paidBy || exp.paidBy);
            exp.expenseDate = body.expenseDate || exp.expenseDate;
            exp.splitMethod = body.splitMethod || exp.splitMethod;
            exp.splitModule = c.SPLIT_METHODS.M3_FAIRNESS.includes(exp.splitMethod) ? 'M3_FAIRNESS' : 'M2_STANDARD';
            exp.criterionId = exp.splitModule === 'M3_FAIRNESS' ? (body.criterionId ? Number(body.criterionId) : exp.criterionId) : null;
            exp.notes = String(body.notes || '').trim();
            exp.updatedAt = new Date().toISOString();

            db.splits = db.splits.filter((s) => s.expenseId !== exp.expenseId);
            calc.splits.forEach((s) => {
                db.splits.push({
                    splitId: db.nextId.split++,
                    expenseId: exp.expenseId,
                    userId: s.userId,
                    inputValue: s.inputValue,
                    shareAmount: fromP(s.sharePaise)
                });
            });

            const [y, m] = exp.expenseDate.split('-').map(Number);
            evaluateBudgetAlert(db, ctx.household.householdId, y, m);
            logActivity(db, ctx.household.householdId, 'EXPENSE', ctx.user.userId, `Updated "${exp.description}" to ${fmt.currency(exp.totalAmount)}`, exp.totalAmount);
            saveDb(db);
            return ok(enrichExpense(db, exp, ctx.user.userId), 'Expense updated.');
        },

        deleteExpense(householdId, expenseId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const exp = db.expenses.find((e) => e.householdId === ctx.household.householdId && e.expenseId === Number(expenseId));
            if (!exp || exp.isDeleted) return fail('Expense not found.', 404);
            if (exp.createdBy !== ctx.user.userId) return fail('Only the expense creator can delete it.', 403);

            const existingSplits = db.splits.filter((s) => s.expenseId === exp.expenseId);
            if (existingSplits.some((s) => getAllocationStatsForSplit(db, s.splitId).hasLocking)) {
                return fail('Cannot delete an expense with settlement allocations. Add an adjustment instead.', 409);
            }

            exp.isDeleted = true;
            exp.updatedAt = new Date().toISOString();
            const [y, m] = exp.expenseDate.split('-').map(Number);
            evaluateBudgetAlert(db, ctx.household.householdId, y, m);
            logActivity(db, ctx.household.householdId, 'EXPENSE', ctx.user.userId, `Deleted expense "${exp.description}" (${fmt.currency(exp.totalAmount)})`, exp.totalAmount);
            saveDb(db);
            return ok({ expenseId: exp.expenseId, isDeleted: true }, 'Expense deleted.');
        },

        createAdjustment(householdId, expenseId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const parent = db.expenses.find((e) => e.householdId === ctx.household.householdId && e.expenseId === Number(expenseId) && !e.isDeleted);
            if (!parent) return fail('Original expense not found.', 404);
            if (parent.createdBy !== ctx.user.userId) return fail('Only the original expense creator can record an adjustment.', 403);

            const desc = String(body.description || `Adjustment for ${parent.description}`).trim();
            const calc = computeSplitShares(body.totalAmount, body.splitMethod || 'EQUAL', body.participants || []);
            if (calc.error) return fail(calc.error, 400);

            const adj = {
                expenseId: db.nextId.expense++,
                householdId: ctx.household.householdId,
                expenseType: 'ADJUSTMENT',
                parentExpenseId: parent.expenseId,
                description: desc,
                category: parent.category,
                totalAmount: fromP(toP(body.totalAmount)),
                paidBy: Number(body.paidBy || parent.paidBy),
                createdBy: ctx.user.userId,
                expenseDate: body.expenseDate || fmt.todayIso(),
                splitModule: c.SPLIT_METHODS.M3_FAIRNESS.includes(body.splitMethod) ? 'M3_FAIRNESS' : 'M2_STANDARD',
                splitMethod: body.splitMethod || 'EQUAL',
                criterionId: null,
                notes: String(body.notes || '').trim(),
                isDeleted: false,
                createdAt: new Date().toISOString(),
                updatedAt: new Date().toISOString()
            };
            db.expenses.push(adj);
            calc.splits.forEach((s) => {
                db.splits.push({
                    splitId: db.nextId.split++,
                    expenseId: adj.expenseId,
                    userId: s.userId,
                    inputValue: s.inputValue,
                    shareAmount: fromP(s.sharePaise)
                });
            });

            const [py, pm] = parent.expenseDate.split('-').map(Number);
            const budgetStatus = evaluateBudgetAlert(db, ctx.household.householdId, py, pm);
            logActivity(db, ctx.household.householdId, 'ADJUSTMENT', ctx.user.userId, `Added adjustment "${desc}" (${fmt.currency(adj.totalAmount)}) linked to "${parent.description}"`, adj.totalAmount);
            saveDb(db);
            return ok({ ...enrichExpense(db, adj, ctx.user.userId), budgetStatus }, 'Adjustment recorded.', 201);
        },

        // ====================================================================
        // M4 — OBLIGATIONS & SETTLEMENTS
        // ====================================================================
        getObligations(householdId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const obs = computeObligations(db, ctx.household.householdId);
            return ok({
                openSplits: obs.openSplits,
                pairwiseSummary: obs.pairwiseSummary
            }, 'Obligations computed dynamically.');
        },

        listSettlements(householdId, params = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            let list = db.settlements.filter((s) => s.householdId === ctx.household.householdId);
            if (params.status) list = list.filter((s) => s.status === params.status);
            if (params.payerId) list = list.filter((s) => s.payerId === Number(params.payerId));
            if (params.payeeId) list = list.filter((s) => s.payeeId === Number(params.payeeId));
            list.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt) || b.settlementId - a.settlementId);
            return ok(list.map((s) => enrichSettlement(db, s)));
        },

        getSettlement(householdId, settlementId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const st = db.settlements.find((s) => s.householdId === ctx.household.householdId && s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            return ok(enrichSettlement(db, st));
        },

        createSettlement(householdId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const payerId = ctx.user.userId;
            const payeeId = Number(body.payeeId);
            const amountPaise = toP(body.amount);

            if (!payeeId || payeeId === payerId) return fail('Please choose a valid recipient.', 400);
            if (amountPaise <= 0) return fail('Payment amount must be greater than ₹0.', 400);

            const allocsInput = Array.isArray(body.allocations) ? body.allocations : [];
            if (allocsInput.length === 0) return fail('Allocate this payment to at least one open split.', 400);

            const obs = computeObligations(db, ctx.household.householdId);
            const openMap = new Map(obs.openSplits.map((o) => [o.splitId, o]));

            let directSum = 0;
            let debtorOffsetSum = 0;
            let creditorOffsetSum = 0;

            for (const al of allocsInput) {
                const sp = openMap.get(Number(al.splitId));
                if (!sp) return fail(`Split #${al.splitId} is not an open obligation.`, 400);
                const ap = toP(al.allocatedAmount);
                if (ap <= 0) return fail('Allocation amounts must be greater than ₹0.', 400);
                if (ap > toP(sp.remainingAvailableToAllocate)) {
                    return fail(`Allocated amount exceeds open balance for "${sp.description}" (${fmt.currency(sp.remainingAvailableToAllocate)}).`, 409, [
                        { field: 'allocations', code: 'OVER_ALLOCATION', message: `Over-allocation on split ${sp.splitId}.` }
                    ]);
                }
                if (al.allocationRole === 'DEBTOR_OFFSET') debtorOffsetSum += ap;
                else if (al.allocationRole === 'CREDITOR_OFFSET') creditorOffsetSum += ap;
                else directSum += ap;
            }

            if (directSum + debtorOffsetSum !== amountPaise) {
                return fail(`Allocated amount (${fmt.currency(fromP(directSum + debtorOffsetSum))}) must match payment amount (${fmt.currency(fromP(amountPaise))}).`, 400);
            }
            if (creditorOffsetSum > 0 && creditorOffsetSum !== debtorOffsetSum) {
                return fail('Creditor offset allocations must equal debtor offset allocations.', 400);
            }

            const stId = db.nextId.settlement++;
            const st = {
                settlementId: stId,
                householdId: ctx.household.householdId,
                payerId,
                payeeId,
                amount: fromP(amountPaise),
                paymentMethod: body.paymentMethod || 'UPI',
                transactionRef: String(body.transactionRef || '').trim(),
                paidDate: body.paidDate || fmt.todayIso(),
                sourceType: body.sourceType === 'OPTIMIZED' ? 'OPTIMIZED' : 'MANUAL',
                payerNotes: String(body.payerNotes || '').trim(),
                status: 'AWAITING_PROOF',
                reviewNote: '',
                reviewedBy: null,
                reviewedAt: null,
                createdAt: new Date().toISOString()
            };
            db.settlements.push(st);

            allocsInput.forEach((al) => {
                db.allocations.push({
                    allocationId: db.nextId.allocation++,
                    settlementId: stId,
                    splitId: Number(al.splitId),
                    allocationRole: al.allocationRole || 'DIRECT',
                    allocatedAmount: fromP(toP(al.allocatedAmount)),
                    status: 'AWAITING_PROOF'
                });
            });

            logActivity(db, ctx.household.householdId, 'SETTLEMENT', payerId, `Recorded settlement of ${fmt.currency(st.amount)} to ${userName(db, payeeId)} (awaiting proof)`, st.amount);
            saveDb(db);
            return ok(enrichSettlement(db, st), 'Settlement recorded. Upload payment proof to submit for verification.', 201);
        },

        cancelSettlement(householdId, settlementId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const st = db.settlements.find((s) => s.householdId === ctx.household.householdId && s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            if (st.payerId !== ctx.user.userId) return fail('Only the payer can cancel this settlement.', 403);
            if (st.status !== 'AWAITING_PROOF') return fail('Only settlements awaiting proof can be cancelled.', 409);

            st.status = 'CANCELLED';
            db.allocations.filter((a) => a.settlementId === st.settlementId).forEach((a) => { a.status = 'CANCELLED'; });
            logActivity(db, ctx.household.householdId, 'SETTLEMENT', ctx.user.userId, `Cancelled settlement #${st.settlementId} (${fmt.currency(st.amount)})`, st.amount);
            saveDb(db);
            return ok(enrichSettlement(db, st), 'Settlement cancelled and reserved allocations released.');
        },

        verifySettlement(householdId, settlementId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const st = db.settlements.find((s) => s.householdId === ctx.household.householdId && s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            if (st.payeeId !== ctx.user.userId) return fail('Only the payee (recipient) can verify this payment.', 403);
            if (st.status !== 'PENDING') return fail('Only pending settlements with proof can be verified.', 409);

            st.status = 'VERIFIED';
            st.reviewedBy = ctx.user.userId;
            st.reviewedAt = new Date().toISOString();
            st.reviewNote = 'Payment verified.';
            db.allocations.filter((a) => a.settlementId === st.settlementId).forEach((a) => { a.status = 'VERIFIED'; });
            const latestProof = db.proofs.filter((p) => p.settlementId === st.settlementId).sort((a, b) => b.versionNo - a.versionNo)[0];
            if (latestProof) latestProof.reviewStatus = 'VERIFIED';

            notify(db, st.payerId, 'SETTLEMENT_VERIFIED', 'Payment verified', `${ctx.user.fullName} verified your payment of ${fmt.currency(st.amount)}.`);
            logActivity(db, ctx.household.householdId, 'SETTLEMENT', ctx.user.userId, `Verified settlement #${st.settlementId} of ${fmt.currency(st.amount)} from ${userName(db, st.payerId)}`, st.amount);
            saveDb(db);
            return ok(enrichSettlement(db, st), 'Payment verified and balances updated.');
        },

        rejectSettlement(householdId, settlementId, body = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const st = db.settlements.find((s) => s.householdId === ctx.household.householdId && s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            if (st.payeeId !== ctx.user.userId) return fail('Only the payee (recipient) can reject this payment.', 403);
            if (st.status !== 'PENDING') return fail('Only pending settlements can be rejected.', 409);
            const note = String(body.reviewNote || '').trim();
            if (!note) return fail('Please provide a reason for rejecting this payment.', 400);

            st.status = 'REJECTED';
            st.reviewedBy = ctx.user.userId;
            st.reviewedAt = new Date().toISOString();
            st.reviewNote = note;
            db.allocations.filter((a) => a.settlementId === st.settlementId).forEach((a) => { a.status = 'REJECTED'; });
            const latestProof = db.proofs.filter((p) => p.settlementId === st.settlementId).sort((a, b) => b.versionNo - a.versionNo)[0];
            if (latestProof) latestProof.reviewStatus = 'REJECTED';

            notify(db, st.payerId, 'SETTLEMENT_REJECTED', 'Payment proof rejected', `${ctx.user.fullName} rejected your proof for ${fmt.currency(st.amount)}: ${note}`);
            logActivity(db, ctx.household.householdId, 'SETTLEMENT', ctx.user.userId, `Rejected settlement #${st.settlementId} from ${userName(db, st.payerId)}: ${note}`, st.amount);
            saveDb(db);
            return ok(enrichSettlement(db, st), 'Settlement rejected. Payer can re-upload a corrected proof.');
        },

        // ====================================================================
        // M5 — TRANSACTION OPTIMIZATION
        // ====================================================================
        getOptimization(householdId) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            return ok(computeOptimization(db, ctx.household.householdId), 'Optimization suggestions computed.');
        },

        // ====================================================================
        // M6 — PAYMENT PROOFS (mock stores metadata + small dataURL preview)
        // ====================================================================
        uploadProof(settlementId, file) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const st = db.settlements.find((s) => s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            if (st.payerId !== auth.user.userId) return fail('Only the payer can upload payment proof.', 403);
            if (st.status !== 'AWAITING_PROOF' && st.status !== 'REJECTED') {
                return fail('Proof can only be uploaded when settlement is awaiting proof or rejected.', 409);
            }
            const valid = fmt.validateFile(file);
            if (!valid.valid) return fail(valid.message, 400);

            return new Promise((resolve) => {
                const finish = (dataUrl) => {
                    const existing = db.proofs.filter((p) => p.settlementId === st.settlementId);
                    const nextVersion = existing.reduce((m, p) => Math.max(m, p.versionNo), 0) + 1;
                    const proof = {
                        proofId: db.nextId.proof++,
                        settlementId: st.settlementId,
                        versionNo: nextVersion,
                        fileName: file.name,
                        mimeType: file.type || 'application/octet-stream',
                        fileSizeBytes: file.size,
                        reviewStatus: 'PENDING',
                        uploadedBy: auth.user.userId,
                        uploadedAt: new Date().toISOString(),
                        mockDataUrl: dataUrl // MOCK-ONLY preview (kept small)
                    };
                    db.proofs.push(proof);
                    st.status = 'PENDING';
                    db.allocations.filter((a) => a.settlementId === st.settlementId).forEach((a) => { a.status = 'PENDING'; });
                    notify(db, st.payeeId, 'SETTLEMENT_PENDING', 'Payment proof uploaded', `${auth.user.fullName} uploaded proof for ${fmt.currency(st.amount)}. Please verify.`);
                    logActivity(db, st.householdId, 'PAYMENT_PROOF', auth.user.userId, `Uploaded proof v${nextVersion} (${file.name}) for settlement #${st.settlementId}`, st.amount);
                    saveDb(db);
                    resolve({ success: true, status: 201, message: 'Proof uploaded. Waiting for payee verification.', data: proof, errors: [] });
                };

                // Only persist inline preview when under 400 KB to protect localStorage quota
                if (file.size <= 400 * 1024 && typeof FileReader !== 'undefined') {
                    const reader = new FileReader();
                    reader.onload = () => finish(reader.result);
                    reader.onerror = () => finish(null);
                    reader.readAsDataURL(file);
                } else {
                    finish(null);
                }
            });
        },

        listProofs(settlementId) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const st = db.settlements.find((s) => s.settlementId === Number(settlementId));
            if (!st) return fail('Settlement not found.', 404);
            if (st.payerId !== auth.user.userId && st.payeeId !== auth.user.userId) {
                return fail('Only the payer and payee can view payment proofs.', 403);
            }
            const list = db.proofs
                .filter((p) => p.settlementId === st.settlementId)
                .sort((a, b) => b.versionNo - a.versionNo);
            return ok(list);
        },

        // ====================================================================
        // M7 — MONTHLY BUDGETS & CHART AGGREGATIONS
        // ====================================================================
        upsertBudget(householdId, year, month, body = {}) {
            const db = loadDb();
            const ctx = requireAdmin(db, householdId);
            if (ctx.error) return ctx.error;
            const amtPaise = toP(body.budgetAmount);
            if (amtPaise <= 0) return fail('Monthly budget must be greater than ₹0.', 400);
            const hId = ctx.household.householdId;
            const y = Number(year);
            const m = Number(month);
            let record = db.budgets.find((b) => b.householdId === hId && b.year === y && b.month === m);
            if (record) {
                record.budgetAmount = fromP(amtPaise);
            } else {
                record = { householdId: hId, year: y, month: m, budgetAmount: fromP(amtPaise), exceededEventActive: false };
                db.budgets.push(record);
            }
            evaluateBudgetAlert(db, hId, y, m);
            logActivity(db, hId, 'BUDGET', ctx.user.userId, `Set ${fmt.monthLabel(y, m)} budget to ${fmt.currency(fromP(amtPaise))}`, fromP(amtPaise));
            saveDb(db);
            return ok(computeBudgetSummary(db, hId, y, m), 'Monthly budget saved.');
        },

        getBudget(householdId, year, month) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            return ok(computeBudgetSummary(db, ctx.household.householdId, year, month));
        },

        getBudgetCharts(householdId, year, month) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            const hId = ctx.household.householdId;
            const y = Number(year);
            const m = Number(month);

            const summary = computeBudgetSummary(db, hId, y, m);
            const catTotals = new Map();
            c.EXPENSE_CATEGORIES.forEach((cat) => catTotals.set(cat.code, 0));

            db.expenses.forEach((e) => {
                if (e.householdId !== hId || e.isDeleted) return;
                const em = effectiveMonthForExpense(db, e);
                if (em.year === y && em.month === m) {
                    catTotals.set(e.category, (catTotals.get(e.category) || 0) + toP(e.totalAmount));
                }
            });

            const categoryBreakdown = c.EXPENSE_CATEGORIES.map((cat) => ({
                category: cat.code,
                label: cat.label,
                amount: fromP(catTotals.get(cat.code) || 0)
            }));

            const monthlyTrend = [];
            for (let i = 5; i >= 0; i--) {
                const d = new Date(y, m - 1 - i, 1);
                const ty = d.getFullYear();
                const tm = d.getMonth() + 1;
                const bs = computeBudgetSummary(db, hId, ty, tm);
                monthlyTrend.push({
                    year: ty,
                    month: tm,
                    label: `${fmt.monthShort(tm)} ${String(ty).slice(2)}`,
                    budgetAmount: bs.budgetAmount,
                    totalSpent: bs.totalSpent
                });
            }

            return ok({
                budgetVsActual: {
                    budgetAmount: summary.budgetAmount,
                    totalSpent: summary.totalSpent,
                    remainingAmount: summary.remainingAmount,
                    exceededAmount: summary.exceededAmount
                },
                categoryBreakdown,
                monthlyTrend
            });
        },

        // ====================================================================
        // M8 — NOTIFICATIONS
        // ====================================================================
        listNotifications(params = {}) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            let list = db.notifications.filter((n) => n.userId === auth.user.userId);
            if (params.unreadOnly === 'true' || params.unreadOnly === true) {
                list = list.filter((n) => !n.isRead);
            }
            if (params.type) list = list.filter((n) => n.type === params.type);
            list.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt));

            const total = list.length;
            const page = Math.max(1, Number(params.page || 1));
            const size = params.size ? Math.max(1, Number(params.size)) : 20;
            const items = list.slice((page - 1) * size, page * size);
            return ok({ items, total, page, size });
        },

        getUnreadCount() {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const unreadCount = db.notifications.filter((n) => n.userId === auth.user.userId && !n.isRead).length;
            return ok({ unreadCount });
        },

        markNotificationRead(notificationId) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const n = db.notifications.find((item) => item.notificationId === Number(notificationId) && item.userId === auth.user.userId);
            if (!n) return fail('Notification not found.', 404);
            n.isRead = true;
            saveDb(db);
            return ok(n, 'Marked as read.');
        },

        markAllNotificationsRead() {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            db.notifications.filter((n) => n.userId === auth.user.userId).forEach((n) => { n.isRead = true; });
            saveDb(db);
            return ok({ updated: true }, 'All notifications marked as read.');
        },

        // ====================================================================
        // M9 — VALIDATION & ACTIVITY HISTORY
        // ====================================================================
        getHistory(householdId, params = {}) {
            const db = loadDb();
            const ctx = requireMember(db, householdId);
            if (ctx.error) return ctx.error;
            let list = db.activities
                .filter((a) => a.householdId === ctx.household.householdId)
                .map((a) => ({ ...a, actorName: userName(db, a.actorId) }));

            if (params.entityType) list = list.filter((a) => a.entityType === params.entityType);
            if (params.actorId) list = list.filter((a) => a.actorId === Number(params.actorId));
            if (params.from) list = list.filter((a) => a.createdAt.slice(0, 10) >= params.from);
            if (params.to) list = list.filter((a) => a.createdAt.slice(0, 10) <= params.to);
            if (params.q) {
                const q = String(params.q).trim().toLowerCase();
                list = list.filter((a) => a.description.toLowerCase().includes(q) || a.actorName.toLowerCase().includes(q) || a.entityType.toLowerCase().includes(q));
            }
            list.sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt) || b.activityId - a.activityId);

            const total = list.length;
            const page = Math.max(1, Number(params.page || 1));
            const size = params.size ? Math.max(1, Number(params.size)) : 12;
            const items = list.slice((page - 1) * size, page * size);
            return ok({ items, total, page, size });
        },

        // ====================================================================
        // MOCK-ONLY (NO BACKEND ENDPOINTS IN docs/api-contract.md)
        // ====================================================================
        updateProfileMockOnly(body = {}) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const fullName = String(body.fullName || '').trim();
            const email = String(body.email || '').trim().toLowerCase();
            const phone = String(body.phone || '').trim();
            if (fullName.length < 2) return fail('Full name must be at least 2 characters.', 400);
            if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return fail('Please enter a valid email address.', 400);
            if (db.users.some((u) => u.userId !== auth.user.userId && u.email.toLowerCase() === email)) {
                return fail('That email address is already used by another account.', 409);
            }
            auth.user.fullName = fullName;
            auth.user.email = email;
            auth.user.phone = phone;
            saveDb(db);
            return ok(formatAuthUser(db, auth.user), 'Profile updated locally (mock-only).');
        },

        getPreferencesMockOnly() {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            const prefs = db.preferences[auth.user.userId] || { expenseUpdates: true, settlementReminders: true, budgetAlerts: true };
            return ok({ ...prefs });
        },

        updatePreferencesMockOnly(body = {}) {
            const db = loadDb();
            const auth = requireAuth(db);
            if (auth.error) return auth.error;
            db.preferences[auth.user.userId] = {
                expenseUpdates: Boolean(body.expenseUpdates),
                settlementReminders: Boolean(body.settlementReminders),
                budgetAlerts: Boolean(body.budgetAlerts)
            };
            saveDb(db);
            return ok({ ...db.preferences[auth.user.userId] }, 'Preferences saved locally (mock-only).');
        },

        resetDemoDataMockOnly() {
            const db = createSeedDb();
            db.sessionUserId = 1; // keep logged in as Rohan after reset
            saveDb(db);
            storage.setPeriod(2026, 12);
            return ok(formatAuthUser(db, db.users[0]), 'Demo data reset to Green Nest December 2026.');
        }
    });

    function createExpenseInternal(db, ctx, body, moduleName) {
        const desc = String(body.description || '').trim();
        if (!desc) return fail('Expense description is required.', 400);
        const category = body.category || 'OTHER';
        if (!c.EXPENSE_CATEGORIES.some((cat) => cat.code === category)) {
            return fail('Invalid expense category.', 400);
        }
        const paidBy = Number(body.paidBy || ctx.user.userId);
        const payerActive = db.members.some((m) => m.householdId === ctx.household.householdId && m.userId === paidBy && m.status === 'ACTIVE');
        if (!payerActive) return fail('Selected payer is not an active household member.', 400);

        const splitMethod = body.splitMethod || 'EQUAL';
        const calc = computeSplitShares(body.totalAmount, splitMethod, body.participants || []);
        if (calc.error) return fail(calc.error, 400, [{ field: calc.field, code: 'INVALID_SPLIT', message: calc.error }]);

        const expenseDate = body.expenseDate || fmt.todayIso();
        const exp = {
            expenseId: db.nextId.expense++,
            householdId: ctx.household.householdId,
            expenseType: 'REGULAR',
            parentExpenseId: null,
            description: desc,
            category,
            totalAmount: fromP(toP(body.totalAmount)),
            paidBy,
            createdBy: ctx.user.userId,
            expenseDate,
            splitModule: moduleName,
            splitMethod,
            criterionId: moduleName === 'M3_FAIRNESS' && body.criterionId ? Number(body.criterionId) : null,
            notes: String(body.notes || '').trim(),
            isDeleted: false,
            createdAt: new Date().toISOString(),
            updatedAt: new Date().toISOString()
        };
        db.expenses.push(exp);

        calc.splits.forEach((s) => {
            db.splits.push({
                splitId: db.nextId.split++,
                expenseId: exp.expenseId,
                userId: s.userId,
                inputValue: s.inputValue,
                shareAmount: fromP(s.sharePaise)
            });
        });

        const [y, m] = expenseDate.split('-').map(Number);
        const budgetStatus = evaluateBudgetAlert(db, ctx.household.householdId, y, m);

        notifyHousehold(
            db,
            ctx.household.householdId,
            ctx.user.userId,
            'EXPENSE_ADDED',
            `${fmt.firstName(ctx.user.fullName)} added ${exp.description}`,
            `${fmt.currency(exp.totalAmount)} was split (${fmt.splitMethodLabel(exp.splitMethod)}) among ${calc.splits.length} flatmates.`
        );
        logActivity(db, ctx.household.householdId, 'EXPENSE', ctx.user.userId, `Added ${exp.description} (${fmt.currency(exp.totalAmount)}) — ${fmt.splitMethodLabel(exp.splitMethod)} split`, exp.totalAmount);
        saveDb(db);

        const enriched = enrichExpense(db, exp, ctx.user.userId);
        return ok({ ...enriched, budgetStatus }, 'Expense recorded successfully.', 201);
    }
})();
