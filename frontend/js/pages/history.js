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

    const ctx = await layout.init({ activePage: 'history', breadcrumb: 'History', showMonthSwitcher: true, allowHistorical: true });
    if (!ctx) return;

    const { session, household, isHistoricalView, historicalMembership } = ctx;
    let members = [];
    let mode = 'transactions';
    let txFilter = 'all';
    let auditPage = 1;

    if (isHistoricalView) {
        const subEl = document.getElementById('history-subtitle');
        const endedStr = historicalMembership && historicalMembership.leftAt ? fmt.fullDate(historicalMembership.leftAt) : 'departure';
        const banner = document.createElement('div');
        banner.className = 'alert alert-info';
        banner.innerHTML = `${icons.get('info')}<span><strong>Read-only historical view:</strong> Showing records from ${fmt.escapeHtml(household.householdName)} created up to ${fmt.escapeHtml(endedStr)}. You cannot create, modify, or view future expenses.</span>`;
        subEl.closest('.page-header').insertAdjacentElement('afterend', banner);
    }

    document.getElementById('audit-entity').innerHTML =
        `<option value="">All entities</option>` +
        c.ACTIVITY_ENTITY_TYPES.map((t) => `<option value="${t}">${fmt.escapeHtml(t)}</option>`).join('');

    async function loadTransactions() {
        const period = storage.getPeriod();
        document.getElementById('history-subtitle').textContent = `Browse all ${fmt.monthName(period.month)} expenses and settlement payments for ${household.householdName}.`;
        document.getElementById('tx-period-label').textContent = fmt.monthLabel(period.year, period.month);

        try {
            const [memRes, expRes, stRes] = await Promise.all([
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.listSettlements(household.householdId)
            ]);
            members = memRes.data || [];
            const expenses = expRes.data || [];
            const settlements = (stRes.data || []).filter((s) => {
                if (!s.paidDate) return true;
                const [sy, sm] = s.paidDate.split('-').map(Number);
                return sy === period.year && sm === period.month;
            });

            const rows = [];
            if (txFilter === 'all' || txFilter === 'expenses') {
                expenses.forEach((e) => {
                    const cat = fmt.categoryMeta(e.category);
                    rows.push({
                        kind: 'expense',
                        id: e.expenseId,
                        icon: cat.icon,
                        title: e.description,
                        notes: e.notes || '',
                        type: e.expenseType === 'ADJUSTMENT' ? 'Adjustment' : 'Expense',
                        paidBy: fmt.firstName(e.paidByName || 'Member'),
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
                                            <div class="min-w-0">
                                                <div class="font-semibold truncate">${fmt.escapeHtml(r.title)}</div>
                                                ${r.notes ? `<div class="text-xs text-subtle truncate">${fmt.escapeHtml(r.notes)}</div>` : ''}
                                            </div>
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
                    } else if (row.kind === 'settlement' && !isHistoricalView) {
                        window.location.href = 'settlements.html';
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
            const data = res.data || {};
            const items = data.items || [];
            const total = data.totalItems !== undefined ? data.totalItems : (data.total || 0);
            const page = data.page || 1;
            const size = data.size || 10;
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
                                    <span class="text-sm font-semibold">${fmt.escapeHtml(a.summary || a.description || a.actionType)}</span>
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
