/* ============================================================================
 * SplitSphere — Expense Detail, Edit, Delete & Adjustments Modal
 * ============================================================================ */

window.SplitSphereExpenseDetail = (function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    async function open({ householdId, expenseId, members, currentUserId, onChanged = null }) {
        let exp;
        try {
            const res = await api.getExpense(householdId, expenseId);
            exp = res.data;
        } catch (err) {
            toast.error(err.message);
            return null;
        }

        const cat = fmt.categoryMeta(exp.category);
        const splitsHtml = (exp.splits || []).map((s) => `
            <tr>
                <td>
                    <div class="flex items-center gap-2">
                        ${fmt.avatarHtml(s.userId, s.fullName, 'avatar-sm')}
                        <span class="font-semibold">${fmt.escapeHtml(fmt.firstName(s.fullName))}${s.userId === currentUserId ? ' <span class="text-subtle text-xs">(you)</span>' : ''}</span>
                    </div>
                </td>
                <td class="text-right tabular-nums">${fmt.currency(s.shareAmount)}</td>
                <td class="text-right tabular-nums text-subtle">${fmt.currency(s.verifiedAllocated)}</td>
                <td class="text-right tabular-nums">${fmt.currency(s.remainingDue)}</td>
                <td>${fmt.statusBadge(s.settlementFlag)}</td>
            </tr>
        `).join('');

        const adjListHtml = exp.adjustments && exp.adjustments.length ? `
            <div class="mt-4">
                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Linked Adjustments</div>
                <div class="stack-list">
                    ${exp.adjustments.map((a) => `
                        <div class="stack-item">
                            <div>
                                <div class="text-sm font-semibold">${fmt.escapeHtml(a.description)}</div>
                                <div class="text-xs text-subtle">${fmt.fullDate(a.expenseDate)} · ${fmt.splitMethodLabel(a.splitMethod)}</div>
                            </div>
                            <div class="font-bold tabular-nums">${fmt.currency(a.totalAmount)}</div>
                        </div>
                    `).join('')}
                </div>
            </div>
        ` : '';

        const lockBanner = exp.lockReason ? `
            <div class="alert alert-info mb-4">
                ${icons.get('info')}
                <span>${fmt.escapeHtml(exp.lockReason)}</span>
            </div>
        ` : '';

        const bodyHtml = `
            ${lockBanner}
            <div class="card-soft flex items-center justify-between gap-4 flex-wrap mb-4">
                <div class="flex items-center gap-3">
                    <span class="icon-tile icon-tile-white">${icons.get(cat.icon)}</span>
                    <div>
                        <div class="font-bold text-lg">${fmt.escapeHtml(exp.description)}</div>
                        <div class="text-xs text-muted">
                            ${fmt.escapeHtml(cat.label)} · ${fmt.fullDate(exp.expenseDate)} · Paid by <strong>${fmt.escapeHtml(fmt.firstName(exp.paidByName))}</strong>
                        </div>
                    </div>
                </div>
                <div class="text-right">
                    <div class="font-bold tabular-nums" style="font-size:1.5rem;">${fmt.currency(exp.totalAmount)}</div>
                    <div class="text-xs text-muted">${fmt.splitMethodLabel(exp.splitMethod)}${exp.criterionName ? ` · ${fmt.escapeHtml(exp.criterionName)}` : ''}</div>
                </div>
            </div>

            ${exp.notes ? `<p class="text-sm text-muted mb-4"><strong>Notes:</strong> ${fmt.escapeHtml(exp.notes)}</p>` : ''}

            <div class="table-wrap">
                <table class="data-table" style="min-width:440px;">
                    <thead>
                        <tr>
                            <th>Member</th>
                            <th class="text-right">Share</th>
                            <th class="text-right">Verified</th>
                            <th class="text-right">Open</th>
                            <th>Status</th>
                        </tr>
                    </thead>
                    <tbody>${splitsHtml}</tbody>
                </table>
            </div>

            ${adjListHtml}

            <div id="adj-form-wrap" class="card-soft mt-4 hidden">
                <div class="font-bold text-sm mb-3">Record linked adjustment</div>
                <p class="text-xs text-muted mb-3">Adjustments keep locked settlement history intact and are attributed to this expense's original month.</p>
                <div class="form-grid">
                    <div class="form-group">
                        <label class="form-label" for="adj-desc">Description</label>
                        <input class="form-control" id="adj-desc" type="text" value="Adjustment for ${fmt.escapeHtml(exp.description)}">
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="adj-amount">Adjustment amount (₹, negative to reduce)</label>
                        <input class="form-control tabular-nums" id="adj-amount" type="number" step="0.01" placeholder="e.g. -300.00 or 200.00">
                    </div>
                </div>
                <div class="form-group mt-3">
                    <label class="form-label" for="adj-notes">Reason / notes <span class="text-danger">*</span></label>
                    <input class="form-control" id="adj-notes" type="text" placeholder="e.g. Discount / late meter charge" required>
                </div>
                <div class="flex justify-end gap-2 mt-3">
                    <button type="button" class="btn btn-sm btn-secondary" id="adj-cancel-btn">Cancel</button>
                    <button type="button" class="btn btn-sm btn-primary" id="adj-submit-btn">Save adjustment</button>
                </div>
            </div>
        `;

        const footerButtons = [];
        if (exp.canDelete) footerButtons.push(`<button type="button" class="btn btn-danger" id="exp-det-delete">${icons.get('trash')} Delete</button>`);
        if (exp.canAdjust) footerButtons.push(`<button type="button" class="btn btn-soft" id="exp-det-adjust">${icons.get('plus')} Add adjustment</button>`);
        if (exp.canEdit) footerButtons.push(`<button type="button" class="btn btn-primary" id="exp-det-edit">${icons.get('edit')} Edit expense</button>`);
        if (!footerButtons.length) footerButtons.push(`<button type="button" class="btn btn-secondary" id="exp-det-close">Close</button>`);

        const handle = modal.open({
            title: exp.expenseType === 'ADJUSTMENT' ? 'Adjustment details' : 'Expense details',
            subtitle: `Recorded by ${fmt.firstName(exp.createdByName)}`,
            size: 'lg',
            bodyHtml,
            footerHtml: footerButtons.join('')
        });

        const el = handle.el;
        const closeBtn = el.querySelector('#exp-det-close');
        if (closeBtn) closeBtn.addEventListener('click', () => handle.close());

        const editBtn = el.querySelector('#exp-det-edit');
        if (editBtn) {
            editBtn.addEventListener('click', () => {
                handle.close();
                window.SplitSphereExpenseModal.open({
                    householdId,
                    members,
                    currentUserId,
                    expense: exp,
                    onSaved: () => { if (typeof onChanged === 'function') onChanged(); }
                });
            });
        }

        const delBtn = el.querySelector('#exp-det-delete');
        if (delBtn) {
            delBtn.addEventListener('click', async () => {
                const okConfirm = await modal.confirm({
                    title: 'Delete expense?',
                    message: `"${exp.description}" (${fmt.currency(exp.totalAmount)}) will be removed from totals and balances.`,
                    confirmText: 'Delete expense',
                    danger: true
                });
                if (!okConfirm) return;
                try {
                    await api.deleteExpense(householdId, exp.expenseId);
                    toast.success('Expense deleted.');
                    handle.close();
                    if (typeof onChanged === 'function') onChanged();
                } catch (err) {
                    toast.error(err.message);
                }
            });
        }

        const adjToggleBtn = el.querySelector('#exp-det-adjust');
        if (adjToggleBtn) {
            adjToggleBtn.addEventListener('click', () => {
                el.querySelector('#adj-form-wrap').classList.toggle('hidden');
            });
            el.querySelector('#adj-cancel-btn').addEventListener('click', () => {
                el.querySelector('#adj-form-wrap').classList.add('hidden');
            });
            el.querySelector('#adj-submit-btn').addEventListener('click', async () => {
                const description = el.querySelector('#adj-desc').value.trim();
                const totalAmount = Number(el.querySelector('#adj-amount').value);
                const notes = el.querySelector('#adj-notes').value.trim();
                if (!description || !Number.isFinite(totalAmount) || totalAmount === 0) {
                    toast.warning('Enter a description and a non-zero adjustment amount (positive or negative).');
                    return;
                }
                if (!notes) {
                    toast.warning('Please enter a reason for this adjustment.');
                    return;
                }
                try {
                    const expSplits = exp.splits || [];
                    const totalPaise = fmt.toPaise(totalAmount);
                    const n = Math.max(1, expSplits.length);
                    const sign = totalPaise < 0 ? -1 : 1;
                    const absTotal = Math.abs(totalPaise);
                    const base = Math.floor(absTotal / n);
                    let rem = absTotal - base * n;
                    const participants = expSplits.map((s) => {
                        const extra = rem > 0 ? 1 : 0;
                        if (rem > 0) rem -= 1;
                        const share = fmt.fromPaise(sign * (base + extra));
                        return { userId: s.userId, shareAmount: share, inputValue: share };
                    });
                    await api.createAdjustment(householdId, exp.expenseId, {
                        description,
                        totalAmount,
                        paidBy: exp.paidBy,
                        notes,
                        participants
                    });
                    toast.success('Adjustment added.');
                    handle.close();
                    if (typeof onChanged === 'function') onChanged();
                } catch (err) {
                    toast.error(fmt.formatErrorSummary(err));
                }
            });
        }

        return handle;
    }

    return Object.freeze({ open });
})();
