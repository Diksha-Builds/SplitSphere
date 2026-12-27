/* ============================================================================
 * SplitSphere — History Page Controller (Transactions + M9 Audit Trail)
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const toast = window.SplitSphereToast;

    const ctx = await layout.init({ activePage: 'history', breadcrumb: 'History', showMonthSwitcher: true });
    if (!ctx) return;

    const { session, household } = ctx;
    let members = [];
    let mode = 'transactions';
    let txFilter = 'all';
    let auditPage = 1;

    document.getElementById('audit-entity').innerHTML =
        `<option value="">All entities</option>` +
        c.ACTIVITY_ENTITY_TYPES.map((t) => `<option value="${t}">${fmt.escapeHtml(t)}</option>`).join('');

    async function loadTransactions() {
        const period = storage.getPeriod();
        document.getElementById('history-subtitle').textContent = `Browse all ${fmt.monthName(period.month)} expenses and settlement payments for ${household.householdName}.`;
        document.getElementById('tx-period-label').textContent = fmt.monthLabel(period.year, period.month);

        try {
            const [memRes, expRes, stRes, optRes] = await Promise.all([
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.listSettlements(household.householdId),
                api.getOptimization(household.householdId)
            ]);
            members = memRes.data || [];
            const expenses = expRes.data || [];
            const settlements = (stRes.data || []).filter((s) => {
                if (!s.paidDate) return true;
                const [sy, sm] = s.paidDate.split('-').map(Number);
                return sy === period.year && sm === period.month;
            });
            const pendingSuggested = (optRes.data && optRes.data.optimizedTransfers || []).filter((t) => t.fromUserId === session.userId);

            const rows = [];
            if (txFilter === 'all' || txFilter === 'expenses') {
                expenses.forEach((e) => {
                    const cat = fmt.categoryMeta(e.category);
                    rows.push({
                        kind: 'expense',
                        id: e.expenseId,
                        icon: cat.icon,
                        title: e.description,
                        type: e.expenseType === 'ADJUSTMENT' ? 'Adjustment' : 'Expense',
                        paidBy: fmt.firstName(e.paidByName),
                        dateLabel: fmt.fullDate(e.expenseDate),
                        sortDate: e.expenseDate,
                        amount: e.totalAmount,
                        status: 'RECORDED'
                    });
                });
            }
            if (txFilter === 'all' || txFilter === 'payments') {
                settlements.forEach((s) => {
                    rows.push({
                        kind: 'settlement',
                        id: s.settlementId,
                        icon: 'swap',
                        title: `Payment to ${fmt.firstName(s.payeeName)}`,
                        type: 'Payment',
                        paidBy: fmt.firstName(s.payerName),
                        dateLabel: fmt.fullDate(s.paidDate),
                        sortDate: s.paidDate || '1900-01-01',
                        amount: s.amount,
                        status: s.status
                    });
                });
                if (!settlements.length) {
                    pendingSuggested.forEach((t) => {
                        rows.push({
                            kind: 'pending-link',
                            payeeId: t.toUserId,
                            amount: t.suggestedAmount,
                            icon: 'swap',
                            title: `Payment to ${fmt.firstName(t.toName)}`,
                            type: 'Payment',
                            paidBy: fmt.firstName(t.fromName),
                            dateLabel: '—',
                            sortDate: '0000-00-00',
                            status: 'PENDING'
                        });
                    });
                }
            }

            const filterLabels = { all: 'All activity', expenses: 'Expenses only', payments: 'Payments only' };
            document.getElementById('tx-active-label').textContent = filterLabels[txFilter];
            document.getElementById('tx-count-label').textContent = `${rows.length} ${rows.length === 1 ? 'record' : 'records'}`;

            const bodyEl = document.getElementById('tx-body');
            if (!rows.length) {
                bodyEl.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('history')}</span><div class="font-semibold">No activity for this filter</div><p class="text-xs text-subtle">Try switching months or choosing "All activity".</p></div>`;
                return;
            }

            bodyEl.innerHTML = `
                <div class="table-wrap">
                    <table class="data-table">
                        <thead>
                            <tr>
                                <th>Transaction</th>
                                <th>Type</th>
                                <th>Paid by</th>
                                <th>Date</th>
                                <th class="text-right">Amount</th>
                                <th>Status</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${rows.map((r, i) => `
                                <tr class="is-clickable" data-row-idx="${i}">
                                    <td>
                                        <div class="cell-with-icon">
                                            <span class="icon-tile icon-tile-sm">${icons.get(r.icon)}</span>
                                            <span class="font-semibold">${fmt.escapeHtml(r.title)}</span>
                                        </div>
                                    </td>
                                    <td class="text-muted">${fmt.escapeHtml(r.type)}</td>
                                    <td class="text-muted">${fmt.escapeHtml(r.paidBy)}</td>
                                    <td class="text-muted" style="white-space:nowrap;">${fmt.escapeHtml(r.dateLabel)}</td>
                                    <td class="text-right font-bold tabular-nums">${fmt.currency(r.amount)}</td>
                                    <td>${fmt.statusBadge(r.status)}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            `;

            bodyEl.querySelectorAll('[data-row-idx]').forEach((tr) => {
                tr.addEventListener('click', () => {
                    const row = rows[Number(tr.dataset.rowIdx)];
                    if (row.kind === 'expense') {
                        window.SplitSphereExpenseDetail.open({
                            householdId: household.householdId,
                            expenseId: row.id,
                            members,
                            currentUserId: session.userId,
                            onChanged: loadTransactions
                        });
                    } else if (row.kind === 'settlement') {
                        window.location.href = 'settlements.html';
                    } else if (row.kind === 'pending-link') {
                        window.location.href = `settle-up.html?payeeId=${row.payeeId}&amount=${row.amount}`;
                    }
                });
            });
        } catch (err) {
            toast.error(err.message);
        }
    }

    async function loadAudit() {
        try {
            if (!members.length) {
                const mr = await api.listMembers(household.householdId);
                members = mr.data || [];
            }
            const actorSel = document.getElementById('audit-actor');
            const prevActor = actorSel.value;
            actorSel.innerHTML = `<option value="">All members</option>` +
                members.map((m) => `<option value="${m.userId}" ${String(m.userId) === prevActor ? 'selected' : ''}>${fmt.escapeHtml(fmt.firstName(m.fullName))}</option>`).join('');

            const res = await api.getHistory(household.householdId, {
                q: document.getElementById('audit-q').value.trim(),
                entityType: document.getElementById('audit-entity').value,
                actorId: actorSel.value,
                from: document.getElementById('audit-from').value,
                to: document.getElementById('audit-to').value,
                page: auditPage,
                size: 10
            });
            const { items, total, page, size } = res.data;
            const body = document.getElementById('audit-body');
            if (!items.length) {
                body.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('search')}</span><div class="font-semibold">No matching audit entries</div><p class="text-xs text-subtle">Try clearing your search or entity filter.</p></div>`;
                document.getElementById('audit-pagination').innerHTML = '';
                return;
            }
            body.innerHTML = `
                <div class="stack-list">
                    ${items.map((a) => `
                        <div class="stack-item">
                            <div>
                                <div class="flex items-center gap-2 flex-wrap">
                                    <span class="badge badge-lavender" style="font-size:10px;">${fmt.escapeHtml(a.entityType)}</span>
                                    <span class="text-sm font-semibold">${fmt.escapeHtml(a.description)}</span>
                                </div>
                                <div class="text-xs text-subtle mt-1">By ${fmt.escapeHtml(fmt.firstName(a.actorName))} · ${fmt.dateTime(a.createdAt)}</div>
                            </div>
                            ${a.amount !== null && a.amount !== undefined ? `<div class="font-bold text-sm tabular-nums">${fmt.currency(a.amount)}</div>` : ''}
                        </div>
                    `).join('')}
                </div>
            `;

            const totalPages = Math.max(1, Math.ceil(total / size));
            document.getElementById('audit-pagination').innerHTML = `
                <div class="pagination">
                    <span>Showing page ${page} of ${totalPages} (${total} entries)</span>
                    <div class="flex gap-2">
                        <button type="button" class="btn btn-sm btn-secondary" id="audit-prev" ${page <= 1 ? 'disabled' : ''}>Prev</button>
                        <button type="button" class="btn btn-sm btn-secondary" id="audit-next" ${page >= totalPages ? 'disabled' : ''}>Next</button>
                    </div>
                </div>
            `;
            document.getElementById('audit-prev').addEventListener('click', () => { auditPage -= 1; loadAudit(); });
            document.getElementById('audit-next').addEventListener('click', () => { auditPage += 1; loadAudit(); });
        } catch (err) {
            toast.error(err.message);
        }
    }

    function switchMode(next) {
        mode = next;
        document.querySelectorAll('#history-mode-tabs .segmented-btn').forEach((b) => b.classList.toggle('is-active', b.dataset.mode === next));
        document.getElementById('tx-section').classList.toggle('hidden', next !== 'transactions');
        document.getElementById('audit-section').classList.toggle('hidden', next !== 'audit');
        if (next === 'transactions') loadTransactions();
        else loadAudit();
    }

    document.querySelectorAll('#history-mode-tabs .segmented-btn').forEach((b) => b.addEventListener('click', () => switchMode(b.dataset.mode)));
    document.querySelectorAll('#tx-filter-tabs .tab-btn').forEach((b) => {
        b.addEventListener('click', () => {
            document.querySelectorAll('#tx-filter-tabs .tab-btn').forEach((x) => x.classList.remove('is-active'));
            b.classList.add('is-active');
            txFilter = b.dataset.filter;
            loadTransactions();
        });
    });

    ['audit-entity', 'audit-actor', 'audit-from', 'audit-to'].forEach((id) => {
        document.getElementById(id).addEventListener('change', () => { auditPage = 1; loadAudit(); });
    });
    document.getElementById('audit-q').addEventListener('input', () => { auditPage = 1; loadAudit(); });
    document.getElementById('audit-reset-btn').addEventListener('click', () => {
        document.getElementById('audit-q').value = '';
        document.getElementById('audit-entity').value = '';
        document.getElementById('audit-actor').value = '';
        document.getElementById('audit-from').value = '';
        document.getElementById('audit-to').value = '';
        auditPage = 1;
        loadAudit();
    });

    layout.onPeriodChange(() => { if (mode === 'transactions') loadTransactions(); });
    await loadTransactions();
})();
