/* ============================================================================
 * SplitSphere — Budget Page Controller (Pure HTML/CSS/SVG — Zero Libraries)
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    document.getElementById('edit-budget-btn').innerHTML = `${icons.get('edit')} <span>Edit monthly limit</span>`;

    const ctx = await layout.init({ activePage: 'budget', breadcrumb: 'Budget', showMonthSwitcher: true });
    if (!ctx) return;

    const { household } = ctx;
    let currentBudget = null;
    const editBtn = document.getElementById('edit-budget-btn');
    if (household.myRole === 'ADMIN') editBtn.classList.remove('hidden');

    function renderDonut(pct, exceeded) {
        const clamped = Math.max(0, Math.min(100, pct));
        const r = 64;
        const circumference = 2 * Math.PI * r;
        const offset = circumference * (1 - clamped / 100);
        const stroke = exceeded ? 'var(--chart-danger)' : 'var(--chart-actual)';
        return `
            <div class="donut-wrap">
                <svg viewBox="0 0 168 168" width="168" height="168" aria-label="${clamped}% budget used">
                    <circle cx="84" cy="84" r="${r}" fill="none" stroke="var(--chart-track)" stroke-width="16"></circle>
                    <circle cx="84" cy="84" r="${r}" fill="none" stroke="${stroke}" stroke-width="16"
                        stroke-linecap="round"
                        stroke-dasharray="${circumference.toFixed(2)}"
                        stroke-dashoffset="${offset.toFixed(2)}"
                        transform="rotate(-90 84 84)"></circle>
                </svg>
                <div class="donut-center">
                    <div class="donut-percent">${pct}%</div>
                    <div class="donut-label">${exceeded ? 'of limit' : 'used'}</div>
                </div>
            </div>
        `;
    }

    function renderTrendChart(trend) {
        if (!trend || !trend.length) {
            return '<p class="text-sm text-muted">No historical data available.</p>';
        }
        const maxVal = Math.max(1000, ...trend.flatMap((t) => [t.budgetAmount || 0, t.totalSpent || 0]));
        const width = 760;
        const height = 220;
        const padLeft = 64;
        const padBottom = 38;
        const padTop = 18;
        const chartW = width - padLeft - 20;
        const chartH = height - padTop - padBottom;
        const slotW = chartW / trend.length;
        const barW = Math.min(28, slotW * 0.28);

        const gridLines = [0, 0.25, 0.5, 0.75, 1].map((f) => {
            const y = padTop + chartH * (1 - f);
            const val = Math.round((maxVal * f) / 1000) * 1000;
            return `
                <line x1="${padLeft}" y1="${y}" x2="${width - 16}" y2="${y}" stroke="var(--chart-grid)" stroke-dasharray="3 3"/>
                <text x="${padLeft - 8}" y="${y + 4}" text-anchor="end" fill="var(--chart-axis)" font-size="11">${val === 0 ? '₹0' : `₹${val / 1000}k`}</text>
            `;
        }).join('');

        const bars = trend.map((t, i) => {
            const cx = padLeft + slotW * i + slotW / 2;
            const bH = Math.max(0, ((t.budgetAmount || 0) / maxVal) * chartH);
            const sH = Math.max(0, ((t.totalSpent || 0) / maxVal) * chartH);
            const over = t.budgetAmount > 0 && t.totalSpent > t.budgetAmount;
            return `
                <g>
                    <rect x="${cx - barW - 3}" y="${padTop + chartH - bH}" width="${barW}" height="${bH}" rx="5" fill="var(--chart-budget)">
                        <title>${t.label} Budget: ${fmt.currency(t.budgetAmount)}</title>
                    </rect>
                    <rect x="${cx + 3}" y="${padTop + chartH - sH}" width="${barW}" height="${sH}" rx="5" fill="${over ? 'var(--chart-danger)' : 'var(--chart-actual)'}">
                        <title>${t.label} Spent: ${fmt.currency(t.totalSpent)}</title>
                    </rect>
                    <text x="${cx}" y="${height - 14}" text-anchor="middle" fill="var(--chart-label)" font-size="12" font-weight="600">${fmt.escapeHtml(t.label)}</text>
                </g>
            `;
        }).join('');

        return `<svg viewBox="0 0 ${width} ${height}" width="100%" style="min-width:520px;max-height:240px;" role="img" aria-label="6-month spending trend">${gridLines}${bars}</svg>`;
    }

    async function loadAll() {
        const period = storage.getPeriod();
        document.getElementById('budget-subtitle').textContent = `Track ${fmt.monthName(period.month)} spending against the ${household.householdName} household limit.`;
        document.getElementById('donut-subtitle').textContent = fmt.monthLabel(period.year, period.month);

        try {
            const [budRes, chartRes] = await Promise.all([
                api.getBudget(household.householdId, period.year, period.month),
                api.getBudgetCharts(household.householdId, period.year, period.month)
            ]);
            currentBudget = budRes.data;
            const hasBudget = Boolean(currentBudget && (currentBudget.hasBudget === true || (currentBudget.budgetAmount !== null && currentBudget.budgetAmount !== undefined && Number(currentBudget.budgetAmount) > 0)));
            const utilization = Number(currentBudget && currentBudget.utilizationPercent || 0);
            const remaining = Number(currentBudget && currentBudget.remainingAmount || 0);
            const exceeded = Number(currentBudget && currentBudget.exceededAmount || 0);
            const charts = chartRes.data;

            const alertBanner = document.getElementById('budget-alert-banner');
            if (currentBudget.isExceeded) {
                alertBanner.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span><strong>Budget exceeded!</strong> ${fmt.monthName(period.month)} spending is ${fmt.currency(exceeded)} over the ${fmt.currency(currentBudget.budgetAmount)} limit.</span></div>`;
            } else if (!hasBudget) {
                alertBanner.innerHTML = `<div class="alert alert-info">${icons.get('info')}<span>No monthly budget is set for ${fmt.monthLabel(period.year, period.month)}. ${household.myRole === 'ADMIN' ? 'Click "Edit monthly limit" to set one.' : 'Ask your Admin to set a monthly limit.'}</span></div>`;
            } else {
                alertBanner.innerHTML = '';
            }

            const leftPct = hasBudget ? Math.max(0, 100 - utilization) : 0;
            document.getElementById('budget-kpis').innerHTML = `
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">Monthly limit</span><span class="icon-tile icon-tile-sm">${icons.get('calendar')}</span></div>
                    <div class="kpi-value">${hasBudget ? fmt.currency(currentBudget.budgetAmount) : 'Not set'}</div>
                    <div class="kpi-meta">${fmt.monthName(period.month)} household budget</div>
                </div>
                <div class="kpi-card is-featured">
                    <div class="kpi-top"><span class="kpi-label">Spent so far</span><span class="icon-tile icon-tile-sm icon-tile-white">${icons.get('wallet')}</span></div>
                    <div class="kpi-value">${fmt.currency(currentBudget.totalSpent)}</div>
                    <div class="kpi-meta">${hasBudget ? `${utilization}% of your limit` : 'Total recorded expenses'}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">${currentBudget.isExceeded ? 'Over budget' : 'Left to spend'}</span><span class="icon-tile icon-tile-sm">${icons.get(currentBudget.isExceeded ? 'alert' : 'check')}</span></div>
                    <div class="kpi-value ${currentBudget.isExceeded ? 'text-danger' : ''}">${hasBudget ? fmt.currency(currentBudget.isExceeded ? exceeded : remaining) : '—'}</div>
                    <div class="kpi-meta">${hasBudget ? (currentBudget.isExceeded ? 'Above monthly limit' : `${leftPct}% of your limit`) : 'Set a limit to track remaining'}</div>
                </div>
            `;

            document.getElementById('cat-subtitle').textContent = `Share of the ${fmt.currency(currentBudget.totalSpent)} spent in ${fmt.monthName(period.month)}`;
            const cats = (charts.categoryBreakdown || []).slice().sort((a, b) => b.amount - a.amount);
            const totalSpent = Math.max(1, currentBudget.totalSpent);
            document.getElementById('budget-categories').innerHTML = cats.map((cat) => {
                const meta = fmt.categoryMeta(cat.category);
                const catLabel = cat.label || meta.label;
                const pct = currentBudget.totalSpent > 0 ? Math.round((cat.amount / totalSpent) * 100) : 0;
                return `
                    <div class="category-bar-item">
                        <div class="category-bar-row">
                            <div class="flex items-center gap-3">
                                <span class="icon-tile icon-tile-sm">${icons.get(meta.icon)}</span>
                                <span class="font-semibold text-sm">${fmt.escapeHtml(catLabel)}</span>
                            </div>
                            <span class="font-bold text-sm tabular-nums ${cat.amount === 0 ? 'text-subtle' : ''}">${fmt.currency(cat.amount)}</span>
                        </div>
                        <div class="progress-track">
                            <div class="progress-fill" style="width:${cat.amount > 0 ? Math.max(2, pct) : 0}%;"></div>
                        </div>
                    </div>
                `;
            }).join('');

            document.getElementById('budget-donut').innerHTML = renderDonut(utilization, currentBudget.isExceeded);
            document.getElementById('donut-footer-label').textContent = currentBudget.isExceeded ? 'Exceeded by' : 'Remaining budget';
            document.getElementById('donut-footer-val').textContent = hasBudget
                ? fmt.currency(currentBudget.isExceeded ? exceeded : remaining)
                : '—';
            document.getElementById('donut-footer-val').className = `tabular-nums ${currentBudget.isExceeded ? 'text-danger' : ''}`;

            document.getElementById('budget-trend-chart').innerHTML = renderTrendChart(charts.monthlyTrend);
        } catch (err) {
            toast.error(err.message);
        }
    }

    editBtn.addEventListener('click', () => {
        const period = storage.getPeriod();
        const handle = modal.open({
            title: `Set ${fmt.monthLabel(period.year, period.month)} budget`,
            subtitle: 'Members are notified if spending exceeds this limit.',
            size: 'sm',
            bodyHtml: `
                <div class="form-group">
                    <label class="form-label" for="bud-limit-input">Monthly limit (₹)</label>
                    <div class="input-with-addon">
                        <span class="input-prefix">₹</span>
                        <input class="form-control has-prefix tabular-nums" id="bud-limit-input" type="number" min="1" step="100" value="${currentBudget && currentBudget.hasBudget ? currentBudget.budgetAmount : 40000}">
                    </div>
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="bud-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="bud-save">Save budget</button>
            `
        });
        handle.el.querySelector('#bud-cancel').addEventListener('click', () => handle.close());
        handle.el.querySelector('#bud-save').addEventListener('click', async () => {
            const val = Number(handle.el.querySelector('#bud-limit-input').value);
            if (!val || val <= 0) { toast.warning('Enter a positive budget limit.'); return; }
            try {
                await api.upsertBudget(household.householdId, period.year, period.month, { budgetAmount: val });
                toast.success('Monthly budget updated.');
                handle.close();
                await loadAll();
                layout.refreshUnreadBadge();
            } catch (err) {
                toast.error(err.message);
            }
        });
    });

    layout.onPeriodChange(loadAll);
    await loadAll();
})();
