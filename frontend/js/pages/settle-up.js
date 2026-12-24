/* ============================================================================
 * SplitSphere — Settle Up Page Controller (Allocations + Optional Proof)
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const c = window.SPLITSPHERE_CONSTANTS;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const toast = window.SplitSphereToast;

    document.getElementById('back-settlements-btn').innerHTML = `${icons.get('arrowLeft')} <span>Back to settlements</span>`;
    document.getElementById('confirm-pay-btn').innerHTML = `${icons.get('check')} <span>Confirm payment</span>`;
    document.getElementById('summary-icon').innerHTML = icons.get('receipt');

    const ctx = await layout.init({ activePage: 'settlements', breadcrumb: 'Settle up', showMonthSwitcher: false });
    if (!ctx) return;

    const { session, household } = ctx;
    const params = fmt.getQueryParams();
    const period = storage.getPeriod();

    let members = [];
    let openSplits = [];
    let optimization = null;
    let selectedMethod = 'UPI';
    let sourceType = params.source === 'OPTIMIZED' ? 'OPTIMIZED' : 'MANUAL';
    let allocState = []; // [{ splitId, description, role, maxAmount, amount, checked }]
    let attachedFile = null;

    document.getElementById('pay-date').value = fmt.todayIso();
    document.getElementById('sum-household').textContent = household.householdName;
    document.getElementById('sum-period').textContent = fmt.monthLabel(period.year, period.month);
    document.getElementById('sum-source').textContent = sourceType;

    // Payment method segmented buttons
    const methodGroup = document.getElementById('pay-method-group');
    methodGroup.innerHTML = c.PAYMENT_METHODS.map((m) => `
        <button type="button" class="segmented-btn ${m.code === selectedMethod ? 'is-active' : ''}" data-method="${m.code}">
            ${icons.get(m.icon)} <span>${fmt.escapeHtml(m.label)}</span>
        </button>
    `).join('');
    methodGroup.querySelectorAll('.segmented-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
            methodGroup.querySelectorAll('.segmented-btn').forEach((b) => b.classList.remove('is-active'));
            btn.classList.add('is-active');
            selectedMethod = btn.dataset.method;
            document.getElementById('pay-method-selected').textContent = fmt.paymentMethodLabel(selectedMethod);
        });
    });

    const proofInput = document.getElementById('settle-proof-input');
    const proofLabel = document.getElementById('settle-proof-label');
    proofInput.addEventListener('change', () => {
        const f = proofInput.files[0];
        if (!f) { attachedFile = null; proofLabel.textContent = 'Attach screenshot or PDF receipt'; return; }
        const v = fmt.validateFile(f);
        if (!v.valid) {
            toast.error(v.message);
            proofInput.value = '';
            attachedFile = null;
            return;
        }
        attachedFile = f;
        proofLabel.textContent = `${f.name} (${Math.max(1, Math.round(f.size / 1024))} KB)`;
    });

    const recipientEl = document.getElementById('pay-recipient');
    const amountEl = document.getElementById('pay-amount');
    const allocWrap = document.getElementById('allocations-container');
    const allocHint = document.getElementById('alloc-sum-hint');

    function getMyTotalOwedPaise() {
        if (!optimization) return 0;
        return optimization.optimizedTransfers
            .filter((t) => t.fromUserId === session.userId)
            .reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
    }

    function updateSummary() {
        const payeeId = Number(recipientEl.value);
        const payee = members.find((m) => m.userId === payeeId);
        const amt = Number(amountEl.value || 0);
        document.getElementById('sum-amount').textContent = fmt.currency(amt);
        document.getElementById('sum-direction').textContent = `${fmt.firstName(session.fullName)} → ${payee ? fmt.firstName(payee.fullName) : '—'}`;
        const afterPaise = Math.max(0, getMyTotalOwedPaise() - fmt.toPaise(amt));
        document.getElementById('sum-after').textContent = fmt.currency(fmt.fromPaise(afterPaise));

        const chosenSumPaise = allocState
            .filter((a) => a.checked && a.role !== 'CREDITOR_OFFSET')
            .reduce((s, a) => s + fmt.toPaise(a.amount), 0);
        const amtPaise = fmt.toPaise(amt);
        if (chosenSumPaise === amtPaise && amtPaise > 0) {
            allocHint.textContent = `Allocations match payment total (${fmt.currency(fmt.fromPaise(chosenSumPaise))}).`;
            allocHint.className = 'text-xs text-success font-semibold';
        } else {
            allocHint.textContent = `Allocated: ${fmt.currency(fmt.fromPaise(chosenSumPaise))} of ${fmt.currency(amt)}`;
            allocHint.className = 'text-xs text-warning font-semibold';
        }
    }

    function renderAllocations() {
        if (!allocState.length) {
            allocWrap.innerHTML = '<div class="card-soft text-xs text-muted">No open splits available to allocate.</div>';
            updateSummary();
            return;
        }
        allocWrap.innerHTML = allocState.map((a, idx) => `
            <div class="participant-input-row card-soft" style="padding:8px 12px;grid-template-columns:auto minmax(0,1fr) 110px;">
                <input type="checkbox" data-alloc-idx="${idx}" ${a.checked ? 'checked' : ''} style="accent-color:var(--lav-400);width:16px;height:16px;">
                <div class="truncate">
                    <div class="text-sm font-semibold truncate">${fmt.escapeHtml(a.description)}</div>
                    <div class="text-xs text-subtle"><span class="badge badge-lavender" style="font-size:10px;padding:1px 6px;">${fmt.escapeHtml(a.role)}</span> Max ${fmt.currency(a.maxAmount)}</div>
                </div>
                <input type="number" class="form-control tabular-nums" step="0.01" min="0" max="${a.maxAmount}" data-alloc-amt="${idx}" value="${Number(a.amount || 0).toFixed(2)}" style="padding:0.35rem 0.5rem;font-size:13px;">
            </div>
        `).join('');

        allocWrap.querySelectorAll('[data-alloc-idx]').forEach((cb) => {
            cb.addEventListener('change', () => {
                allocState[Number(cb.dataset.allocIdx)].checked = cb.checked;
                updateSummary();
            });
        });
        allocWrap.querySelectorAll('[data-alloc-amt]').forEach((inp) => {
            inp.addEventListener('input', () => {
                const idx = Number(inp.dataset.allocAmt);
                allocState[idx].amount = Math.min(allocState[idx].maxAmount, Math.max(0, Number(inp.value || 0)));
                updateSummary();
            });
        });
        updateSummary();
    }

    function autoAllocate() {
        const payeeId = Number(recipientEl.value);
        let remainingPaise = fmt.toPaise(amountEl.value || 0);

        // First check if an optimized transfer matches this payee
        const optMatch = optimization && optimization.optimizedTransfers.find(
            (t) => t.fromUserId === session.userId && t.toUserId === payeeId
        );

        const eligible = openSplits.filter((s) => s.remainingAvailableToAllocate > 0 && (s.debtorUserId === session.userId || s.creditorUserId === payeeId));
        if (optMatch && sourceType === 'OPTIMIZED' && remainingPaise === fmt.toPaise(optMatch.suggestedAmount)) {
            allocState = optMatch.suggestedAllocations.map((sa) => {
                const os = openSplits.find((x) => x.splitId === sa.splitId);
                return {
                    splitId: sa.splitId,
                    description: os ? os.description : `Split #${sa.splitId}`,
                    role: sa.allocationRole,
                    maxAmount: os ? os.remainingAvailableToAllocate : sa.allocatedAmount,
                    amount: sa.allocatedAmount,
                    checked: true
                };
            });
            renderAllocations();
            return;
        }

        // Direct splits first, then debtor/creditor offsets if needed
        const direct = eligible.filter((s) => s.debtorUserId === session.userId && s.creditorUserId === payeeId);
        const debtorOther = eligible.filter((s) => s.debtorUserId === session.userId && s.creditorUserId !== payeeId);
        const creditorOther = eligible.filter((s) => s.debtorUserId !== session.userId && s.creditorUserId === payeeId);

        const built = [];
        direct.forEach((s) => {
            const maxP = fmt.toPaise(s.remainingAvailableToAllocate);
            const takeP = Math.min(remainingPaise, maxP);
            remainingPaise -= takeP;
            built.push({
                splitId: s.splitId,
                description: s.description,
                role: 'DIRECT',
                maxAmount: s.remainingAvailableToAllocate,
                amount: fmt.fromPaise(takeP),
                checked: takeP > 0
            });
        });

        if (remainingPaise > 0) {
            let dRem = remainingPaise;
            debtorOther.forEach((s) => {
                if (dRem <= 0) return;
                const takeP = Math.min(dRem, fmt.toPaise(s.remainingAvailableToAllocate));
                dRem -= takeP;
                built.push({
                    splitId: s.splitId,
                    description: `${s.description} (offset)`,
                    role: 'DEBTOR_OFFSET',
                    maxAmount: s.remainingAvailableToAllocate,
                    amount: fmt.fromPaise(takeP),
                    checked: takeP > 0
                });
            });
            let cRem = remainingPaise - dRem;
            creditorOther.forEach((s) => {
                if (cRem <= 0) return;
                const takeP = Math.min(cRem, fmt.toPaise(s.remainingAvailableToAllocate));
                cRem -= takeP;
                built.push({
                    splitId: s.splitId,
                    description: `${s.description} (offset)`,
                    role: 'CREDITOR_OFFSET',
                    maxAmount: s.remainingAvailableToAllocate,
                    amount: fmt.fromPaise(takeP),
                    checked: takeP > 0
                });
            });
        }

        allocState = built;
        renderAllocations();
    }

    try {
        const [memRes, obsRes, optRes] = await Promise.all([
            api.listMembers(household.householdId),
            api.getObligations(household.householdId),
            api.getOptimization(household.householdId)
        ]);
        members = (memRes.data || []).filter((m) => m.status === 'ACTIVE');
        openSplits = (obsRes.data && obsRes.data.openSplits) || [];
        optimization = optRes.data;

        const others = members.filter((m) => m.userId !== session.userId);
        recipientEl.innerHTML = others.map((m) => `<option value="${m.userId}">${fmt.escapeHtml(m.fullName)}</option>`).join('');

        const defaultOpt = optimization.optimizedTransfers.find((t) => t.fromUserId === session.userId);
        if (params.payeeId) {
            recipientEl.value = String(params.payeeId);
        } else if (defaultOpt) {
            recipientEl.value = String(defaultOpt.toUserId);
            sourceType = 'OPTIMIZED';
            document.getElementById('sum-source').textContent = sourceType;
        }
        if (params.amount) {
            amountEl.value = Number(params.amount).toFixed(2);
        } else if (defaultOpt) {
            amountEl.value = Number(defaultOpt.suggestedAmount).toFixed(2);
        }

        autoAllocate();
    } catch (err) {
        toast.error(err.message);
    }

    recipientEl.addEventListener('change', autoAllocate);
    amountEl.addEventListener('input', updateSummary);
    document.getElementById('auto-alloc-btn').addEventListener('click', autoAllocate);

    document.getElementById('settle-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const alertEl = document.getElementById('settle-alert');
        alertEl.innerHTML = '';

        const payeeId = Number(recipientEl.value);
        const amount = Number(amountEl.value);
        const paidDate = document.getElementById('pay-date').value;
        const transactionRef = document.getElementById('pay-ref').value.trim();
        const payerNotes = document.getElementById('pay-notes').value.trim();

        const allocations = allocState
            .filter((a) => a.checked && Number(a.amount) > 0)
            .map((a) => ({
                splitId: a.splitId,
                allocationRole: a.role,
                allocatedAmount: Number(a.amount)
            }));

        if (!payeeId || !amount || amount <= 0) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Choose a recipient and enter a valid amount.</span></div>`;
            return;
        }
        if (!allocations.length) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Select at least one open split allocation.</span></div>`;
            return;
        }

        const btn = document.getElementById('confirm-pay-btn');
        btn.disabled = true;
        try {
            const res = await api.createSettlement(household.householdId, {
                payeeId,
                amount,
                paymentMethod: selectedMethod,
                transactionRef,
                paidDate,
                sourceType,
                payerNotes,
                allocations
            });
            if (attachedFile && res.data && res.data.settlementId) {
                await api.uploadProof(res.data.settlementId, attachedFile);
                toast.success('Payment & proof submitted! Waiting for verification.');
            } else {
                toast.success('Settlement recorded! Upload proof on the Settlements page.');
            }
            window.location.href = 'settlements.html';
        } catch (err) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(err.message)}</span></div>`;
        } finally {
            btn.disabled = false;
        }
    });
})();
