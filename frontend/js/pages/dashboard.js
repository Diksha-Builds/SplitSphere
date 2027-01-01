/* ============================================================================
 * SplitSphere — Dashboard Page Controller
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const toast = window.SplitSphereToast;

    document.getElementById('dash-settle-btn').innerHTML = `${icons.get('swap')} <span>Settle up</span>`;
    document.getElementById('dash-add-expense-btn').innerHTML = `${icons.get('plus')} <span>Add expense</span>`;
    document.getElementById('dash-view-history').innerHTML = `<span>View history</span> ${icons.get('arrowRight')}`;
    document.getElementById('dash-view-settlements').innerHTML = `${icons.get('arrowRight')} <span>View settlements</span>`;

    const ctx = await layout.init({ activePage: 'dashboard', breadcrumb: 'Dashboard', showMonthSwitcher: true });
    if (!ctx) return;

    const { session, household } = ctx;
    let members = [];

    document.getElementById('dash-greeting').textContent = `${fmt.greeting()}, ${fmt.firstName(session.fullName)}`;
    document.getElementById('dash-subtitle').textContent = `Here's what's happening with your shared expenses at ${household.householdName}.`;

    async function loadDashboard() {
        const period = storage.getPeriod();
        document.getElementById('dash-eyebrow').textContent = `${fmt.monthName(period.month).toUpperCase()} OVERVIEW`;

        try {
            const [memRes, expRes, obsRes, budRes] = await Promise.all([
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.getObligations(household.householdId),
                api.getBudget(household.householdId, period.year, period.month)
            ]);

            members = (memRes.data || []).filter((m) => m.status === 'ACTIVE');
            const expenses = expRes.data || [];
            const obligations = obsRes.data || { openSplits: [], pairwiseSummary: [], memberBalances: [] };
            const budget = budRes.data;

            const totalPaise = expenses.reduce((sum, e) => sum + fmt.toPaise(e.totalAmount), 0);
            const totalSpent = fmt.fromPaise(totalPaise);
            const memberCount = Math.max(1, members.length);
            const equalShare = fmt.fromPaise(Math.round(totalPaise / memberCount));

            // User's balance computed directly from split-level obligations (no optimization engine required)
            const myBal = (obligations.memberBalances || []).find((b) => b.userId === session.userId);
            const pairwise = obligations.pairwiseSummary || [];
            const myOutgoing = pairwise.filter((t) => t.fromUserId === session.userId && Number(t.verifiedOutstanding) > 0);
            const myIncoming = pairwise.filter((t) => t.toUserId === session.userId && Number(t.verifiedOutstanding) > 0);

            const owePaise = myBal
                ? fmt.toPaise(myBal.totalUserOwes)
                : myOutgoing.reduce((s, t) => s + fmt.toPaise(t.verifiedOutstanding), 0);
            const owedPaise = myBal
                ? fmt.toPaise(myBal.totalOwedToUser)
                : myIncoming.reduce((s, t) => s + fmt.toPaise(t.verifiedOutstanding), 0);
            const netPaise = owedPaise - owePaise;

            let balanceTitle = 'All settled up';
            let balanceMeta = 'No unpaid balances';
            if (netPaise < 0) {
                balanceTitle = `You owe ${fmt.currency(fmt.fromPaise(-netPaise))}`;
                balanceMeta = `Net balance: -${fmt.currency(fmt.fromPaise(-netPaise))}`;
            } else if (netPaise > 0) {
                balanceTitle = `You are owed ${fmt.currency(fmt.fromPaise(netPaise))}`;
                balanceMeta = `Net balance: +${fmt.currency(fmt.fromPaise(netPaise))}`;
            }

            document.getElementById('dash-kpis').innerHTML = `
                <div class="kpi-card">
                    <div class="kpi-top">
                        <span class="kpi-label">Total expenses</span>
                        <span class="icon-tile icon-tile-sm">${icons.get('wallet')}</span>
                    </div>
                    <div class="kpi-value">${fmt.currency(totalSpent)}</div>
                    <div class="kpi-meta">${expenses.length} household ${expenses.length === 1 ? 'expense' : 'expenses'}</div>
                </div>
                <div class="kpi-card is-featured">
                    <div class="kpi-top">
                        <span class="kpi-label">Your balance</span>
                        <span class="icon-tile icon-tile-sm icon-tile-white">${icons.get('swap')}</span>
                    </div>
                    <div class="kpi-value" style="font-size:1.65rem;">${fmt.escapeHtml(balanceTitle)}</div>
                    <div class="kpi-meta">${fmt.escapeHtml(balanceMeta)}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top">
                        <span class="kpi-label">Equal share</span>
                        <span class="icon-tile icon-tile-sm">${icons.get('users')}</span>
                    </div>
                    <div class="kpi-value">${fmt.currency(equalShare)}</div>
                    <div class="kpi-meta">Per person · ${memberCount} ${memberCount === 1 ? 'flatmate' : 'flatmates'}</div>
                </div>
            `;

            // Recent transactions
            document.getElementById('dash-tx-subtitle').textContent = `All shared expenses in ${fmt.monthName(period.month)}`;
            const txContainer = document.getElementById('dash-transactions');
            if (!expenses.length) {
                txContainer.innerHTML = `
                    <div class="empty-state">
                        <span class="icon-tile">${icons.get('receipt')}</span>
                        <div class="font-semibold">No expenses for ${fmt.escapeHtml(fmt.monthLabel(period.year, period.month))}</div>
                        <p class="text-xs text-subtle">Click "Add expense" to record your first shared purchase.</p>
                    </div>
                `;
            } else {
                const rows = expenses.slice(0, 8).map((exp) => {
                    const cat = fmt.categoryMeta(exp.category);
                    return `
                        <tr class="is-clickable" data-expense-id="${exp.expenseId}">
                            <td>
                                <div class="cell-with-icon">
                                    <span class="icon-tile icon-tile-sm">${icons.get(cat.icon)}</span>
                                    <div class="truncate">
                                        <div class="font-semibold truncate">${fmt.escapeHtml(exp.description)}</div>
                                        ${exp.notes ? `<div class="text-xs text-subtle truncate">${fmt.escapeHtml(exp.notes)}</div>` : ''}
                                        ${exp.expenseType === 'ADJUSTMENT' ? '<span class="badge badge-lavender" style="font-size:10px;padding:1px 6px;">Adjustment</span>' : ''}
                                    </div>
                                </div>
                            </td>
                            <td class="text-muted">${fmt.escapeHtml(fmt.firstName(exp.paidByName || 'Member'))}</td>
                            <td class="text-muted" style="white-space:nowrap;">${fmt.shortDate(exp.expenseDate)}</td>
                            <td class="text-right font-bold tabular-nums">${fmt.currency(exp.totalAmount)}</td>
                        </tr>
                    `;
                }).join('');
                txContainer.innerHTML = `
                    <div class="table-wrap">
                        <table class="data-table">
                            <thead>
                                <tr>
                                    <th>Expense</th>
                                    <th>Paid by</th>
                                    <th>Date</th>
                                    <th class="text-right">Amount</th>
                                </tr>
                            </thead>
                            <tbody>${rows}</tbody>
                        </table>
                    </div>
                `;
                txContainer.querySelectorAll('[data-expense-id]').forEach((row) => {
                    row.addEventListener('click', () => {
                        window.SplitSphereExpenseDetail.open({
                            householdId: household.householdId,
                            expenseId: Number(row.dataset.expenseId),
                            members,
                            currentUserId: session.userId,
                            onChanged: loadDashboard
                        });
                    });
                });
            }

            // Unpaid pairwise dues
            const activePairs = pairwise.filter((t) => Number(t.verifiedOutstanding) > 0);
            document.getElementById('dash-pending-badge').textContent = `${activePairs.length} unpaid`;
            const pendingEl = document.getElementById('dash-pending-list');
            if (!activePairs.length) {
                pendingEl.innerHTML = `<div class="text-sm text-success font-semibold flex items-center gap-2">${icons.get('checkCircle')} Everyone is all settled up!</div>`;
            } else {
                pendingEl.innerHTML = `<div class="stack-list">${activePairs.slice(0, 4).map((t) => {
                    const fromLabel = t.fromUserId === session.userId ? 'You' : fmt.firstName(t.fromName);
                    const toLabel = t.toUserId === session.userId ? 'You' : fmt.firstName(t.toName);
                    return `
                        <div class="stack-item">
                            <div>
                                <div class="text-sm font-semibold">${fmt.escapeHtml(fromLabel)} → ${fmt.escapeHtml(toLabel)}</div>
                                <div class="text-xs text-subtle">${Number(t.pendingVerification) > 0 ? `${fmt.currency(t.pendingVerification)} awaiting verification` : 'Unpaid balance'}</div>
                            </div>
                            <div class="font-bold tabular-nums">${fmt.currency(t.verifiedOutstanding)}</div>
                        </div>
                    `;
                }).join('')}</div>`;
            }

            // Budget snapshot
            const badgeEl = document.getElementById('dash-budget-badge');
            const bodyEl = document.getElementById('dash-budget-body');
            const hasBudget = budget && (budget.hasBudget === true || (budget.budgetAmount !== null && budget.budgetAmount !== undefined && Number(budget.budgetAmount) > 0));
            if (!hasBudget) {
                badgeEl.textContent = 'No limit set';
                badgeEl.className = 'badge badge-neutral';
                bodyEl.innerHTML = `
                    <div class="text-sm text-muted">Spent <strong>${fmt.currency(totalSpent)}</strong> so far.</div>
                    <a href="budget.html" class="btn-link text-xs mt-2">${household.myRole === 'ADMIN' ? 'Set monthly budget' : 'View budget analytics'} ${icons.get('arrowRight')}</a>
                `;
            } else {
                const pct = Number(budget.utilizationPercent || 0);
                badgeEl.textContent = `${pct}% used`;
                badgeEl.className = `badge ${budget.isExceeded ? 'badge-danger' : pct >= 80 ? 'badge-lavender' : 'badge-success'}`;
                const barCls = budget.isExceeded ? 'is-danger' : pct >= 90 ? 'is-warning' : '';
                bodyEl.innerHTML = `
                    <div class="progress-track progress-track-lg">
                        <div class="progress-fill ${barCls}" style="width:${Math.min(100, pct)}%;"></div>
                    </div>
                    <div class="flex items-center justify-between gap-2 text-xs mt-3">
                        <span class="text-muted tabular-nums">${fmt.currency(budget.totalSpent)} of ${fmt.currency(budget.budgetAmount)}</span>
                        <span class="font-bold tabular-nums ${budget.isExceeded ? 'text-danger' : ''}">
                            ${budget.isExceeded ? `${fmt.currency(budget.exceededAmount)} over` : `${fmt.currency(budget.remainingAmount)} left`}
                        </span>
                    </div>
                `;
            }
        } catch (err) {
            toast.error(err.message);
        }
    }

    document.getElementById('dash-add-expense-btn').addEventListener('click', () => {
        const period = storage.getPeriod();
        const defDate = `${period.year}-${String(period.month).padStart(2, '0')}-${String(Math.min(28, new Date().getDate())).padStart(2, '0')}`;
        window.SplitSphereExpenseModal.open({
            householdId: household.householdId,
            members,
            currentUserId: session.userId,
            defaultDate: defDate,
            onSaved: loadDashboard
        });
    });

    layout.onPeriodChange(loadDashboard);
    await loadDashboard();
})();
