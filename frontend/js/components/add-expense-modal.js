/* ============================================================================
 * SplitSphere — Add / Edit Expense Modal (M2 Standard + M3 Fairness Splits)
 * Supports: EQUAL, EXACT, PERCENTAGE, SHARE, DAYS_STAYED, CUSTOM_USAGE
 * ============================================================================ */

window.SplitSphereExpenseModal = (function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    async function open({ householdId, members, currentUserId, expense = null, defaultDate = null, onSaved = null }) {
        const isEdit = Boolean(expense);
        let criteria = [];
        try {
            const crRes = await api.listFairnessCriteria(householdId);
            criteria = crRes.data || [];
        } catch (_err) {
            criteria = [];
        }

        const activeMembers = (members || []).filter((m) => m.status === 'ACTIVE');
        let selectedMethod = expense ? expense.splitMethod : 'EQUAL';
        let selectedCriterionId = expense && expense.criterionId ? expense.criterionId : (criteria[0] ? criteria[0].criterionId : null);
        const selectedUserIds = new Set(
            expense && Array.isArray(expense.splits)
                ? expense.splits.map((s) => s.userId)
                : activeMembers.map((m) => m.userId)
        );
        const inputValues = {};
        activeMembers.forEach((m) => {
            const prev = expense && expense.splits ? expense.splits.find((s) => s.userId === m.userId) : null;
            if (prev) inputValues[m.userId] = prev.inputValue;
            else inputValues[m.userId] = selectedMethod === 'PERCENTAGE' ? (100 / Math.max(1, selectedUserIds.size)).toFixed(2) : 1;
        });

        const categoryOptions = c.EXPENSE_CATEGORIES.map((cat) =>
            `<option value="${cat.code}" ${(expense ? expense.category : 'CLEANING') === cat.code ? 'selected' : ''}>${fmt.escapeHtml(cat.label)}</option>`
        ).join('');

        const payerOptions = activeMembers.map((m) => {
            const label = m.userId === currentUserId ? `${fmt.firstName(m.fullName)} (you)` : fmt.firstName(m.fullName);
            const selected = (expense ? expense.paidBy : currentUserId) === m.userId ? 'selected' : '';
            return `<option value="${m.userId}" ${selected}>${fmt.escapeHtml(label)}</option>`;
        }).join('');

        const methodsAll = isEdit && expense && expense.splitModule === 'M3_FAIRNESS'
            ? [...c.SPLIT_METHODS.M3_FAIRNESS]
            : isEdit
                ? [...c.SPLIT_METHODS.M2_STANDARD]
                : [...c.SPLIT_METHODS.M2_STANDARD, ...c.SPLIT_METHODS.M3_FAIRNESS];

        const bodyHtml = `
            <form id="expense-modal-form" class="flex flex-col gap-4" novalidate>
                <div id="expense-form-alert"></div>
                <div class="form-group">
                    <label class="form-label" for="exp-desc">Expense name</label>
                    <input class="form-control" id="exp-desc" type="text" placeholder="e.g. Cleaning supplies" value="${fmt.escapeHtml(expense ? expense.description : '')}" required>
                </div>

                <div class="form-grid">
                    <div class="form-group">
                        <label class="form-label" for="exp-amount">Amount</label>
                        <div class="input-with-addon">
                            <span class="input-prefix">₹</span>
                            <input class="form-control has-prefix tabular-nums" id="exp-amount" type="number" step="0.01" min="0.01" placeholder="1200.00" value="${expense ? expense.totalAmount : ''}" required>
                        </div>
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="exp-category">Category</label>
                        <select class="form-control" id="exp-category">${categoryOptions}</select>
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="exp-date">Date</label>
                        <input class="form-control" id="exp-date" type="date" value="${fmt.escapeHtml(expense ? expense.expenseDate : (defaultDate || fmt.todayIso()))}" required>
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="exp-payer">Paid by</label>
                        <select class="form-control" id="exp-payer">${payerOptions}</select>
                    </div>
                </div>

                <div class="form-group">
                    <label class="form-label">Split with</label>
                    <div class="chip-group" id="exp-member-chips"></div>
                </div>

                <div class="form-group">
                    <label class="form-label">Split method</label>
                    <div class="segmented segmented-block" id="exp-split-tabs">
                        ${methodsAll.map((m) => `
                            <button type="button" class="segmented-btn ${m === selectedMethod ? 'is-active' : ''}" data-method="${m}" style="font-size:12px;padding:0.45rem 0.55rem;">
                                ${fmt.escapeHtml(c.SPLIT_METHOD_LABELS[m])}
                            </button>
                        `).join('')}
                    </div>
                </div>

                <div id="exp-fairness-box" class="card-soft hidden">
                    <div class="flex items-center justify-between gap-2 flex-wrap mb-2">
                        <span class="text-xs font-bold">Fair usage criterion</span>
                        <button type="button" class="btn-link text-xs" id="exp-toggle-new-criterion">${icons.get('plus')} New criterion</button>
                    </div>
                    <select class="form-control" id="exp-criterion"></select>
                    <div id="exp-new-criterion-form" class="hidden mt-3 flex flex-col gap-2">
                        <div class="form-grid">
                            <input class="form-control" id="new-crit-name" type="text" placeholder="Criterion name (e.g. Guest nights)">
                            <input class="form-control" id="new-crit-unit" type="text" placeholder="Unit label (e.g. nights, kWh)">
                        </div>
                        <div class="flex justify-end">
                            <button type="button" class="btn btn-sm btn-primary" id="save-new-criterion-btn">Save criterion</button>
                        </div>
                    </div>
                </div>

                <div id="exp-custom-inputs-wrap" class="hidden"></div>

                <div class="split-preview-bar" id="exp-preview-bar">
                    <span class="font-semibold" id="exp-preview-label">Equal</span>
                    <span class="text-muted tabular-nums" id="exp-preview-summary">Enter an amount to preview</span>
                </div>

                <div class="form-group">
                    <label class="form-label" for="exp-notes">Notes <span class="optional">(optional)</span></label>
                    <textarea class="form-control" id="exp-notes" placeholder="Bill reference, store name, or remarks">${fmt.escapeHtml(expense ? expense.notes || '' : '')}</textarea>
                </div>
            </form>
        `;

        const footerHtml = `
            <button type="button" class="btn btn-secondary" id="exp-cancel-btn">Cancel expense</button>
            <button type="button" class="btn btn-primary" id="exp-save-btn">${isEdit ? 'Save changes' : 'Save expense'}</button>
        `;

        const handle = modal.open({
            title: isEdit ? 'Edit expense' : 'Add expense',
            subtitle: isEdit ? 'Update shared purchase details and split shares.' : 'Enter a shared purchase for your household.',
            size: 'lg',
            bodyHtml,
            footerHtml
        });

        const el = handle.el;
        const alertEl = el.querySelector('#expense-form-alert');
        const amountEl = el.querySelector('#exp-amount');
        const chipsEl = el.querySelector('#exp-member-chips');
        const customWrap = el.querySelector('#exp-custom-inputs-wrap');
        const fairnessBox = el.querySelector('#exp-fairness-box');
        const critSelect = el.querySelector('#exp-criterion');
        const previewLabel = el.querySelector('#exp-preview-label');
        const previewSummary = el.querySelector('#exp-preview-summary');

        function renderCriteriaSelect() {
            const matching = criteria.filter((cr) => cr.criterionType === selectedMethod);
            if (matching.length && !matching.some((cr) => cr.criterionId === Number(selectedCriterionId))) {
                selectedCriterionId = matching[0].criterionId;
            }
            if (matching.length) {
                critSelect.innerHTML = matching.map((cr) => `<option value="${cr.criterionId}" ${cr.criterionId === Number(selectedCriterionId) ? 'selected' : ''}>${fmt.escapeHtml(cr.criterionName)} (${fmt.escapeHtml(cr.unitLabel)})</option>`).join('');
            } else if (expense && expense.criterionId && expense.splitMethod === selectedMethod) {
                critSelect.innerHTML = `<option value="${expense.criterionId}" selected>${fmt.escapeHtml(expense.criterionName || 'Current criterion')}${expense.unitLabel ? ` (${fmt.escapeHtml(expense.unitLabel)})` : ''}</option>`;
            } else {
                selectedCriterionId = null;
                critSelect.innerHTML = `<option value="">No ${selectedMethod === 'DAYS_STAYED' ? 'Days stayed' : 'Custom usage'} criteria yet — create one</option>`;
            }
        }

        function currentCriterionUnit() {
            const cr = criteria.find((x) => x.criterionId === Number(critSelect.value));
            if (cr) return cr.unitLabel;
            return selectedMethod === 'DAYS_STAYED' ? 'days' : 'units';
        }

        function renderChips() {
            chipsEl.innerHTML = activeMembers.map((m) => {
                const sel = selectedUserIds.has(m.userId);
                return `
                    <button type="button" class="chip ${sel ? 'is-selected' : ''}" data-uid="${m.userId}">
                        ${sel ? icons.get('check') : ''}
                        <span>${fmt.escapeHtml(fmt.firstName(m.fullName))}</span>
                    </button>
                `;
            }).join('');
            chipsEl.querySelectorAll('.chip').forEach((btn) => {
                btn.addEventListener('click', () => {
                    const uid = Number(btn.dataset.uid);
                    if (selectedUserIds.has(uid)) {
                        if (selectedUserIds.size === 1) {
                            toast.warning('At least one member must be selected.');
                            return;
                        }
                        selectedUserIds.delete(uid);
                    } else {
                        selectedUserIds.add(uid);
                        if (inputValues[uid] === undefined) inputValues[uid] = selectedMethod === 'PERCENTAGE' ? 0 : 1;
                    }
                    renderChips();
                    renderCustomInputs();
                    updatePreview();
                });
            });
        }

        function initDefaultsForMethod(method) {
            const ids = Array.from(selectedUserIds);
            const total = Number(amountEl.value || 0);
            if (method === 'EQUAL') {
                ids.forEach((id) => { inputValues[id] = 1; });
            } else if (method === 'EXACT') {
                const each = ids.length ? Math.floor((total * 100) / ids.length) : 0;
                let rem = Math.round(total * 100) - each * ids.length;
                ids.forEach((id) => {
                    const extra = rem > 0 ? 1 : 0;
                    if (rem > 0) rem -= 1;
                    inputValues[id] = ((each + extra) / 100).toFixed(2);
                });
            } else if (method === 'PERCENTAGE') {
                const each = ids.length ? Math.floor(10000 / ids.length) : 0;
                let rem = 10000 - each * ids.length;
                ids.forEach((id) => {
                    const extra = rem > 0 ? 1 : 0;
                    if (rem > 0) rem -= 1;
                    inputValues[id] = ((each + extra) / 100).toFixed(2);
                });
            } else if (method === 'SHARE') {
                ids.forEach((id) => { inputValues[id] = 1; });
            } else if (method === 'DAYS_STAYED') {
                ids.forEach((id) => { inputValues[id] = 30; });
            } else if (method === 'CUSTOM_USAGE') {
                ids.forEach((id) => { inputValues[id] = 10; });
            }
        }

        function renderCustomInputs() {
            const isFairness = c.SPLIT_METHODS.M3_FAIRNESS.includes(selectedMethod);
            fairnessBox.classList.toggle('hidden', !isFairness);
            if (isFairness) renderCriteriaSelect();

            if (selectedMethod === 'EQUAL') {
                customWrap.classList.add('hidden');
                customWrap.innerHTML = '';
                return;
            }
            const unitSuffix = selectedMethod === 'EXACT' ? '₹'
                : selectedMethod === 'PERCENTAGE' ? '%'
                    : selectedMethod === 'SHARE' ? 'sh'
                        : currentCriterionUnit();

            customWrap.classList.remove('hidden');
            const ids = Array.from(selectedUserIds);
            customWrap.innerHTML = `
                <div class="participant-input-list">
                    ${ids.map((uid) => {
                        const m = activeMembers.find((x) => x.userId === uid);
                        const val = inputValues[uid] !== undefined ? inputValues[uid] : 0;
                        return `
                            <div class="participant-input-row">
                                <div class="flex items-center gap-2 truncate">
                                    ${fmt.avatarHtml(uid, m ? m.fullName : '', 'avatar-sm')}
                                    <span class="text-sm font-semibold truncate">${fmt.escapeHtml(m ? fmt.firstName(m.fullName) : `User ${uid}`)}</span>
                                </div>
                                <div class="input-with-addon">
                                    <input class="form-control tabular-nums participant-val-input" type="number" step="0.01" min="0" data-uid="${uid}" value="${val}" style="padding:0.4rem 0.55rem;font-size:13px;">
                                </div>
                                <div class="text-right text-xs font-semibold tabular-nums text-muted" data-share-for="${uid}">— (${fmt.escapeHtml(unitSuffix)})</div>
                            </div>
                        `;
                    }).join('')}
                </div>
            `;
            customWrap.querySelectorAll('.participant-val-input').forEach((inp) => {
                inp.addEventListener('input', () => {
                    inputValues[Number(inp.dataset.uid)] = inp.value;
                    updatePreview();
                });
            });
        }

        function getParticipantsPayload() {
            return Array.from(selectedUserIds).map((uid) => ({
                userId: uid,
                inputValue: selectedMethod === 'EQUAL' ? 1 : Number(inputValues[uid] || 0)
            }));
        }

        function updatePreview() {
            previewLabel.textContent = c.SPLIT_METHOD_LABELS[selectedMethod];
            const total = Number(amountEl.value || 0);
            const ids = Array.from(selectedUserIds);
            if (!total || total <= 0 || !ids.length) {
                previewSummary.textContent = `Enter an amount · ${ids.length} ${ids.length === 1 ? 'flatmate' : 'flatmates'}`;
                previewSummary.className = 'text-muted tabular-nums';
                return;
            }
            if (selectedMethod === 'EQUAL') {
                const each = total / ids.length;
                previewSummary.textContent = `${fmt.currency(each)} each · ${ids.length} ${ids.length === 1 ? 'flatmate' : 'flatmates'}`;
                previewSummary.className = 'text-muted tabular-nums';
                return;
            }

            const totalP = fmt.toPaise(total);
            const parts = getParticipantsPayload();

            if (selectedMethod === 'EXACT') {
                const sumP = parts.reduce((a, p) => a + fmt.toPaise(p.inputValue), 0);
                const diff = totalP - sumP;
                parts.forEach((p) => {
                    const slot = customWrap.querySelector(`[data-share-for="${p.userId}"]`);
                    if (slot) slot.textContent = fmt.currency(p.inputValue);
                });
                if (diff === 0) {
                    previewSummary.textContent = `Matched ${fmt.currency(total)}`;
                    previewSummary.className = 'text-success font-semibold tabular-nums';
                } else {
                    previewSummary.textContent = diff > 0 ? `${fmt.currency(fmt.fromPaise(diff))} left to assign` : `${fmt.currency(fmt.fromPaise(-diff))} over total`;
                    previewSummary.className = 'text-danger font-semibold tabular-nums';
                }
                return;
            }

            if (selectedMethod === 'PERCENTAGE') {
                const sumPct = parts.reduce((a, p) => a + p.inputValue, 0);
                parts.forEach((p) => {
                    const slot = customWrap.querySelector(`[data-share-for="${p.userId}"]`);
                    if (slot) slot.textContent = fmt.currency((total * p.inputValue) / 100);
                });
                if (Math.abs(sumPct - 100) <= 0.01) {
                    previewSummary.textContent = `100% allocated`;
                    previewSummary.className = 'text-success font-semibold tabular-nums';
                } else {
                    previewSummary.textContent = `${Number(sumPct.toFixed(2))}% allocated (must be 100%)`;
                    previewSummary.className = 'text-danger font-semibold tabular-nums';
                }
                return;
            }

            // SHARE / DAYS_STAYED / CUSTOM_USAGE
            const sumW = parts.reduce((a, p) => a + p.inputValue, 0);
            if (sumW <= 0) {
                previewSummary.textContent = 'Enter values greater than 0';
                previewSummary.className = 'text-danger font-semibold';
                return;
            }
            parts.forEach((p) => {
                const slot = customWrap.querySelector(`[data-share-for="${p.userId}"]`);
                if (slot) slot.textContent = fmt.currency((total * p.inputValue) / sumW);
            });
            const unit = selectedMethod === 'SHARE' ? 'shares' : currentCriterionUnit();
            previewSummary.textContent = `Total ${Number(sumW.toFixed(2))} ${unit} · ${fmt.currency(total)}`;
            previewSummary.className = 'text-success font-semibold tabular-nums';
        }

        // Tab switching
        el.querySelectorAll('#exp-split-tabs .segmented-btn').forEach((btn) => {
            btn.addEventListener('click', () => {
                el.querySelectorAll('#exp-split-tabs .segmented-btn').forEach((b) => b.classList.remove('is-active'));
                btn.classList.add('is-active');
                selectedMethod = btn.dataset.method;
                initDefaultsForMethod(selectedMethod);
                renderCustomInputs();
                updatePreview();
            });
        });

        critSelect.addEventListener('change', () => {
            selectedCriterionId = Number(critSelect.value);
            updatePreview();
        });

        el.querySelector('#exp-toggle-new-criterion').addEventListener('click', () => {
            el.querySelector('#exp-new-criterion-form').classList.toggle('hidden');
        });

        el.querySelector('#save-new-criterion-btn').addEventListener('click', async () => {
            const name = el.querySelector('#new-crit-name').value.trim();
            const unit = el.querySelector('#new-crit-unit').value.trim();
            if (!name || !unit) {
                toast.warning('Enter both criterion name and unit label.');
                return;
            }
            try {
                const res = await api.createFairnessCriterion(householdId, {
                    criterionType: selectedMethod === 'DAYS_STAYED' ? 'DAYS_STAYED' : 'CUSTOM_USAGE',
                    criterionName: name,
                    unitLabel: unit
                });
                criteria.push(res.data);
                selectedCriterionId = res.data.criterionId;
                el.querySelector('#new-crit-name').value = '';
                el.querySelector('#new-crit-unit').value = '';
                el.querySelector('#exp-new-criterion-form').classList.add('hidden');
                renderCriteriaSelect();
                updatePreview();
                toast.success('Fairness criterion added.');
            } catch (err) {
                toast.error(err.message);
            }
        });

        amountEl.addEventListener('input', updatePreview);
        el.querySelector('#exp-cancel-btn').addEventListener('click', () => handle.close());

        el.querySelector('#exp-save-btn').addEventListener('click', async () => {
            alertEl.innerHTML = '';
            const description = el.querySelector('#exp-desc').value.trim();
            const totalAmount = Number(amountEl.value);
            const category = el.querySelector('#exp-category').value;
            const expenseDate = el.querySelector('#exp-date').value;
            const paidBy = Number(el.querySelector('#exp-payer').value);
            const notes = el.querySelector('#exp-notes').value.trim();
            const participants = getParticipantsPayload();

            if (!description) {
                alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Please enter an expense name.</span></div>`;
                return;
            }
            if (!totalAmount || totalAmount <= 0) {
                alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Please enter a valid amount greater than ₹0.</span></div>`;
                return;
            }

            const payload = {
                description,
                category,
                totalAmount,
                paidBy,
                expenseDate,
                splitMethod: selectedMethod,
                notes,
                participants
            };
            const isFairness = c.SPLIT_METHODS.M3_FAIRNESS.includes(selectedMethod);
            if (isFairness) {
                payload.criterionId = Number(critSelect.value) || null;
                if (!payload.criterionId) {
                    alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Select or create a matching fairness criterion for this split method.</span></div>`;
                    return;
                }
            }

            const saveBtn = el.querySelector('#exp-save-btn');
            saveBtn.disabled = true;
            try {
                let res;
                if (isEdit) {
                    res = await api.updateExpense(householdId, expense.expenseId, payload);
                } else if (isFairness) {
                    res = await api.createFairnessExpense(householdId, payload);
                } else {
                    res = await api.createExpense(householdId, payload);
                }
                if (res.data && res.data.budgetStatus && res.data.budgetStatus.budgetAlertTriggered) {
                    toast.warning('Monthly budget exceeded! Alert sent to flatmates.');
                } else {
                    toast.success(isEdit ? 'Expense updated.' : 'Expense saved.');
                }
                handle.close();
                if (window.SplitSphereLayout) window.SplitSphereLayout.refreshUnreadBadge();
                if (typeof onSaved === 'function') onSaved(res.data);
            } catch (err) {
                alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(fmt.formatErrorSummary(err))}</span></div>`;
            } finally {
                saveBtn.disabled = false;
            }
        });

        renderChips();
        renderCustomInputs();
        updatePreview();
        return handle;
    }

    return Object.freeze({ open });
})();
