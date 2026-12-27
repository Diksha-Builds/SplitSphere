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
            const [memR, expR, optR, budR] = await Promise.allSettled([
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.getOptimization(household.householdId),
                api.getBudget(household.householdId, period.year, period.month)
            ]);

            members = (memR.status === 'fulfilled' && memR.value && memR.value.data) || [];
            const expenses = (expR.status === 'fulfilled' && expR.value && expR.value.data) || [];
            const opt = (optR.status === 'fulfilled' && optR.value && optR.value.data) || { optimizedTransfers: [] };
            const budget = (budR.status === 'fulfilled' && budR.value) ? budR.value.data : null;

            const totalPaise = expenses.reduce((sum, e) => sum + fmt.toPaise(e.totalAmount), 0);
            const totalSpent = fmt.fromPaise(totalPaise);
            const memberCount = Math.max(1, members.length);
            const equalShare = fmt.fromPaise(Math.round(totalPaise / memberCount));

            // User's net balance from optimized transfers
            const myOutgoing = opt.optimizedTransfers.filter((t) => t.fromUserId === session.userId);
            const myIncoming = opt.optimizedTransfers.filter((t) => t.toUserId === session.userId);
            const owePaise = myOutgoing.reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
            const owedPaise = myIncoming.reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
            const netPaise = owedPaise - owePaise;

            let balanceTitle = 'All settled up';
            let balanceMeta = 'No pending payments';
            if (netPaise < 0) {
                balanceTitle = `You owe ${fmt.currency(fmt.fromPaise(-netPaise))}`;
                balanceMeta = myOutgoing.length === 1
                    ? `One payment to ${fmt.firstName(myOutgoing[0].toName)}`
                    : `${myOutgoing.length} suggested payments`;
            } else if (netPaise > 0) {
                balanceTitle = `You're owed ${fmt.currency(fmt.fromPaise(netPaise))}`;
                balanceMeta = myIncoming.length === 1
                    ? `From ${fmt.firstName(myIncoming[0].fromName)}`
                    : `From ${myIncoming.length} flatmates`;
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
                                        ${exp.expenseType === 'ADJUSTMENT' ? '<span class="badge badge-lavender" style="font-size:10px;padding:1px 6px;">Adjustment</span>' : ''}
                                    </div>
                                </div>
                            </td>
                            <td class="text-muted">${fmt.escapeHtml(fmt.firstName(exp.paidByName))}</td>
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

            // Pending settlements
            const transfers = opt.optimizedTransfers || [];
            document.getElementById('dash-pending-badge').textContent = `${transfers.length} pending`;
            const pendingEl = document.getElementById('dash-pending-list');
            if (!transfers.length) {
                pendingEl.innerHTML = `<div class="text-sm text-success font-semibold flex items-center gap-2">${icons.get('checkCircle')} Everyone is all settled up!</div>`;
            } else {
                pendingEl.innerHTML = `<div class="stack-list">${transfers.slice(0, 4).map((t) => {
                    const fromLabel = t.fromUserId === session.userId ? 'You' : fmt.firstName(t.fromName);
                    const toLabel = t.toUserId === session.userId ? 'You' : fmt.firstName(t.toName);
                    return `
                        <div class="stack-item">
                            <div>
                                <div class="text-sm font-semibold">${fmt.escapeHtml(fromLabel)} → ${fmt.escapeHtml(toLabel)}</div>
                                <div class="text-xs text-subtle">Awaiting payment</div>
                            </div>
                            <div class="font-bold tabular-nums">${fmt.currency(t.suggestedAmount)}</div>
                        </div>
                    `;
                }).join('')}</div>`;
            }

            // Budget snapshot
            const badgeEl = document.getElementById('dash-budget-badge');
            const bodyEl = document.getElementById('dash-budget-body');
            if (!budget || !budget.hasBudget) {
                badgeEl.textContent = 'No limit set';
                badgeEl.className = 'badge badge-neutral';
                bodyEl.innerHTML = `
                    <div class="text-sm text-muted">Spent <strong>${fmt.currency(totalSpent)}</strong> so far.</div>
                    <a href="budget.html" class="btn-link text-xs mt-2">${household.myRole === 'ADMIN' ? 'Set monthly budget' : 'View budget analytics'} ${icons.get('arrowRight')}</a>
                `;
            } else {
                const pct = budget.utilizationPercent;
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
