/* ============================================================================
 * SplitSphere — Settle Up Page Controller (Direct Splits + Proof Preview)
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

    const ctx = await layout.init({ activePage: 'settlements', breadcrumb: 'Record payment', showMonthSwitcher: false });
    if (!ctx) return;

    const { session, household } = ctx;
    const params = fmt.getQueryParams();
    const period = storage.getPeriod();

    let members = [];
    let openSplits = [];
    let pairwiseSummary = [];
    let myTotalOwesPaise = 0;
    let selectedMethod = 'UPI';
    let allocState = [];
    let attachedFile = null;
    let previewUrl = null;

    document.getElementById('pay-date').value = fmt.todayIso();
    document.getElementById('sum-household').textContent = household.householdName;
    document.getElementById('sum-period').textContent = fmt.monthLabel(period.year, period.month);

    const methodGroup = document.getElementById('pay-method-group');
    const payRefGroup = document.getElementById('pay-ref-group');
    const payRefInput = document.getElementById('pay-ref');
    const cashMethodNote = document.getElementById('cash-method-note');
    const proofGroup = document.getElementById('settle-proof-group');

    function syncMethodUi() {
        const isUpi = selectedMethod === 'UPI';
        document.getElementById('pay-method-selected').textContent = fmt.paymentMethodLabel(selectedMethod);
        if (payRefGroup) payRefGroup.classList.toggle('hidden', !isUpi);
        if (payRefInput) payRefInput.required = isUpi;
        if (cashMethodNote) cashMethodNote.classList.toggle('hidden', isUpi);
        if (proofGroup) proofGroup.classList.toggle('hidden', !isUpi);
        if (!isUpi) {
            clearProof();
            const errRef = document.getElementById('err-pay-ref');
            if (errRef) errRef.textContent = '';
            if (payRefInput) payRefInput.classList.remove('is-invalid');
        }
        updateUpiPanel();
    }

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
            syncMethodUi();
        });
    });

    // Payment proof picker with preview, replace, and remove
    const proofInput = document.getElementById('settle-proof-input');
    const proofEmpty = document.getElementById('settle-proof-empty');
    const proofChooseBtn = document.getElementById('settle-proof-choose-btn');
    const proofPreviewArea = document.getElementById('settle-proof-preview-area');
    const proofName = document.getElementById('settle-proof-name');
    const proofMeta = document.getElementById('settle-proof-meta');
    const proofVisual = document.getElementById('settle-proof-visual');
    const proofReplaceBtn = document.getElementById('settle-proof-replace-btn');
    const proofRemoveBtn = document.getElementById('settle-proof-remove-btn');
    const proofErr = document.getElementById('err-proof');

    function revokePreview() {
        if (previewUrl) {
            URL.revokeObjectURL(previewUrl);
            previewUrl = null;
        }
    }

    function clearProof() {
        revokePreview();
        attachedFile = null;
        proofInput.value = '';
        proofVisual.innerHTML = '';
        proofPreviewArea.classList.add('hidden');
        proofEmpty.classList.remove('hidden');
    }

    function acceptProof(file) {
        proofErr.textContent = '';
        if (!file) { clearProof(); return; }
        const v = fmt.validateFile(file);
        if (!v.valid) {
            clearProof();
            proofErr.textContent = v.message;
            return;
        }
        revokePreview();
        attachedFile = file;
        proofName.textContent = file.name;
        proofMeta.textContent = `${Math.max(1, Math.round(file.size / 1024))} KB · ${file.type || file.name.split('.').pop().toUpperCase()}`;
        if ((file.type && file.type.startsWith('image/')) || /\.(jpe?g|png)$/i.test(file.name)) {
            previewUrl = URL.createObjectURL(file);
            proofVisual.innerHTML = `<img src="${previewUrl}" alt="Payment proof preview" class="proof-preview-img">`;
        } else {
            proofVisual.innerHTML = `<div class="proof-file-badge">${icons.get('file')} <span class="text-sm font-semibold">PDF document ready to upload</span></div>`;
        }
        proofEmpty.classList.add('hidden');
        proofPreviewArea.classList.remove('hidden');
    }

    proofChooseBtn.addEventListener('click', (e) => { e.stopPropagation(); proofInput.click(); });
    proofEmpty.addEventListener('click', () => proofInput.click());
    proofReplaceBtn.addEventListener('click', () => proofInput.click());
    proofRemoveBtn.addEventListener('click', clearProof);
    proofInput.addEventListener('change', () => acceptProof(proofInput.files[0]));
    window.addEventListener('beforeunload', revokePreview);

    const recipientEl = document.getElementById('pay-recipient');
    const amountEl = document.getElementById('pay-amount');
    const allocWrap = document.getElementById('allocations-container');
    const allocHint = document.getElementById('alloc-sum-hint');
    const upiPanel = document.getElementById('upi-pay-panel');
    const upiRecipientNameEl = document.getElementById('upi-recipient-name');
    const upiIdRow = document.getElementById('upi-id-row');
    const upiRecipientIdEl = document.getElementById('upi-recipient-id');
    const upiMissingMsg = document.getElementById('upi-missing-msg');
    const upiQrWrap = document.getElementById('upi-qr-wrap');
    const upiQrBox = document.getElementById('upi-qr-box');
    const upiQrNote = document.getElementById('upi-qr-note');
    const copyUpiBtn = document.getElementById('copy-upi-btn');

    let currentUpiId = '';

    copyUpiBtn.addEventListener('click', async () => {
        if (!currentUpiId) return;
        try {
            if (navigator.clipboard && navigator.clipboard.writeText) {
                await navigator.clipboard.writeText(currentUpiId);
            } else {
                const ta = document.createElement('textarea');
                ta.value = currentUpiId;
                ta.style.position = 'fixed';
                ta.style.opacity = '0';
                document.body.appendChild(ta);
                ta.select();
                document.execCommand('copy');
                document.body.removeChild(ta);
            }
            toast.success('UPI ID copied.');
        } catch (_e) {
            toast.error('Could not copy UPI ID. Please copy it manually.');
        }
    });

    function updateUpiPanel() {
        if (!upiPanel) return;
        if (selectedMethod !== 'UPI') {
            upiPanel.classList.add('hidden');
            return;
        }
        upiPanel.classList.remove('hidden');

        const payeeId = Number(recipientEl.value);
        const payee = members.find((m) => m.userId === payeeId);
        const amt = Number(amountEl.value || 0);
        const name = payee ? payee.fullName : '—';
        const upiId = payee && payee.upiId ? String(payee.upiId).trim() : '';
        currentUpiId = upiId;
        upiRecipientNameEl.textContent = name;

        if (!upiId) {
            upiIdRow.classList.add('hidden');
            upiQrWrap.classList.add('hidden');
            upiQrBox.innerHTML = '';
            upiQrNote.classList.add('hidden');
            upiMissingMsg.classList.remove('hidden');
            return;
        }

        upiMissingMsg.classList.add('hidden');
        upiIdRow.classList.remove('hidden');
        upiRecipientIdEl.textContent = upiId;
        upiQrNote.classList.remove('hidden');

        if (amt > 0 && typeof window.qrcode === 'function') {
            const upiUri = `upi://pay?pa=${encodeURIComponent(upiId).replace('%40', '@')}&pn=${encodeURIComponent(name)}&am=${amt.toFixed(2)}&cu=INR`;
            try {
                const qr = window.qrcode(0, 'M');
                qr.addData(upiUri);
                qr.make();
                upiQrBox.innerHTML = qr.createSvgTag(4, 2);
                const svg = upiQrBox.querySelector('svg');
                if (svg) {
                    svg.setAttribute('width', '156');
                    svg.setAttribute('height', '156');
                    svg.setAttribute('role', 'img');
                    svg.setAttribute('aria-label', `UPI QR for ${name}`);
                }
                upiQrWrap.classList.remove('hidden');
            } catch (_e) {
                upiQrBox.innerHTML = '';
                upiQrWrap.classList.add('hidden');
            }
        } else {
            upiQrBox.innerHTML = '';
            upiQrWrap.classList.add('hidden');
        }
    }

    function updateSummary() {
        const payeeId = Number(recipientEl.value);
        const payee = members.find((m) => m.userId === payeeId);
        const amt = Number(amountEl.value || 0);
        document.getElementById('sum-amount').textContent = fmt.currency(amt);
        document.getElementById('sum-direction').textContent = `${fmt.firstName(session.fullName)} → ${payee ? fmt.firstName(payee.fullName) : '—'}`;
        const afterPaise = Math.max(0, myTotalOwesPaise - fmt.toPaise(amt));
        document.getElementById('sum-after').textContent = fmt.currency(fmt.fromPaise(afterPaise));

        const chosenSumPaise = allocState
            .filter((a) => a.checked)
            .reduce((s, a) => s + fmt.toPaise(a.amount), 0);
        const amtPaise = fmt.toPaise(amt);
        if (chosenSumPaise === amtPaise && amtPaise > 0) {
            allocHint.textContent = `Allocated ${fmt.currency(fmt.fromPaise(chosenSumPaise))} — matches payment total.`;
            allocHint.className = 'text-xs text-success font-semibold';
        } else {
            allocHint.textContent = `Allocated: ${fmt.currency(fmt.fromPaise(chosenSumPaise))} of ${fmt.currency(amt)}`;
            allocHint.className = 'text-xs text-warning font-semibold';
        }
        updateUpiPanel();
    }

    function renderAllocations() {
        if (!allocState.length) {
            allocWrap.innerHTML = '<div class="card-soft text-xs text-muted">No unpaid expense splits owed to this flatmate.</div>';
            updateSummary();
            return;
        }
        allocWrap.innerHTML = allocState.map((a, idx) => `
            <div class="participant-input-row card-soft" style="padding:8px 12px;grid-template-columns:auto minmax(0,1fr) 110px;">
                <input type="checkbox" data-alloc-idx="${idx}" ${a.checked ? 'checked' : ''} style="accent-color:var(--lav-400);width:16px;height:16px;">
                <div class="truncate">
                    <div class="text-sm font-semibold truncate">${fmt.escapeHtml(a.description)}</div>
                    <div class="text-xs text-subtle">Open: ${fmt.currency(a.maxAmount)}</div>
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

        const direct = openSplits.filter(
            (s) => Number(s.remainingAvailableToAllocate) > 0
                && s.debtorUserId === session.userId
                && s.creditorUserId === payeeId
        );

        allocState = direct.map((s) => {
            const maxP = fmt.toPaise(s.remainingAvailableToAllocate);
            const takeP = Math.min(remainingPaise, maxP);
            remainingPaise -= takeP;
            return {
                splitId: s.splitId,
                description: s.description,
                role: 'DIRECT',
                maxAmount: s.remainingAvailableToAllocate,
                amount: fmt.fromPaise(takeP),
                checked: takeP > 0
            };
        });
        renderAllocations();
    }

    try {
        const [memRes, obsRes] = await Promise.all([
            api.listMembers(household.householdId),
            api.getObligations(household.householdId)
        ]);
        members = (memRes.data || []).filter((m) => m.status === 'ACTIVE');
        const obs = obsRes.data || {};
        openSplits = obs.openSplits || [];
        pairwiseSummary = obs.pairwiseSummary || [];

        myTotalOwesPaise = pairwiseSummary
            .filter((p) => p.fromUserId === session.userId)
            .reduce((s, p) => s + fmt.toPaise(p.verifiedOutstanding), 0);

        const others = members.filter((m) => m.userId !== session.userId);
        recipientEl.innerHTML = others.map((m) => `<option value="${m.userId}">${fmt.escapeHtml(m.fullName)}</option>`).join('');

        const firstOwed = pairwiseSummary.find((p) => p.fromUserId === session.userId && Number(p.verifiedOutstanding) > 0);
        if (params.payeeId) {
            recipientEl.value = String(params.payeeId);
        } else if (firstOwed) {
            recipientEl.value = String(firstOwed.toUserId);
        }
        if (params.amount) {
            amountEl.value = Number(params.amount).toFixed(2);
        } else if (firstOwed) {
            amountEl.value = Number(firstOwed.verifiedOutstanding).toFixed(2);
        }

        autoAllocate();
    } catch (err) {
        toast.error(fmt.formatErrorSummary(err));
    }

    recipientEl.addEventListener('change', () => {
        const pair = pairwiseSummary.find((p) => p.fromUserId === session.userId && p.toUserId === Number(recipientEl.value));
        if (pair && Number(pair.verifiedOutstanding) > 0) {
            amountEl.value = Number(pair.verifiedOutstanding).toFixed(2);
        }
        autoAllocate();
    });
    amountEl.addEventListener('input', updateSummary);
    document.getElementById('auto-alloc-btn').addEventListener('click', autoAllocate);

    document.getElementById('settle-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const alertEl = document.getElementById('settle-alert');
        const formEl = document.getElementById('settle-form');
        alertEl.innerHTML = '';
        fmt.clearFieldErrors(formEl, ['err-pay-date', 'err-pay-ref', 'err-proof']);

        const isUpi = selectedMethod === 'UPI';
        const payeeId = Number(recipientEl.value);
        const amount = Number(amountEl.value);
        const paidDate = document.getElementById('pay-date').value;
        const transactionRef = isUpi ? document.getElementById('pay-ref').value.trim() : '';
        const payerNotes = document.getElementById('pay-notes').value.trim();

        const allocations = allocState
            .filter((a) => a.checked && Number(a.amount) > 0)
            .map((a) => ({
                splitId: a.splitId,
                allocationRole: 'DIRECT',
                allocatedAmount: Number(a.amount)
            }));

        if (!payeeId || !amount || amount <= 0) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Choose a recipient and enter a valid positive amount.</span></div>`;
            return;
        }
        if (isUpi && !/^\d{12}$/.test(transactionRef)) {
            document.getElementById('err-pay-ref').textContent = 'UPI payments require a valid 12-digit UTR number.';
            payRefInput.classList.add('is-invalid');
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Enter the exact 12-digit UTR number for this UPI payment.</span></div>`;
            return;
        }
        if (isUpi && !attachedFile) {
            proofErr.textContent = 'Please attach a JPG, PNG, or PDF payment proof before submitting a UPI payment.';
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Attach your payment proof (JPG, PNG, or PDF) to submit this UPI payment.</span></div>`;
            return;
        }
        if (!allocations.length) {
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>Select at least one unpaid expense to allocate this payment.</span></div>`;
            return;
        }

        const btn = document.getElementById('confirm-pay-btn');
        btn.disabled = true;
        btn.innerHTML = `<span>Saving…</span>`;
        let createdSettlementId = null;
        try {
            const res = await api.createSettlement(household.householdId, {
                payeeId,
                amount,
                paymentMethod: selectedMethod,
                transactionRef: isUpi ? transactionRef : undefined,
                paidDate,
                sourceType: 'MANUAL',
                payerNotes,
                allocations
            });
            createdSettlementId = res.data && res.data.settlementId;

            if (isUpi) {
                btn.innerHTML = `<span>Uploading proof…</span>`;
                try {
                    await api.uploadProof(createdSettlementId, attachedFile);
                } catch (uploadErr) {
                    // Roll back the unbacked AWAITING_PROOF record so user can fix/replace proof cleanly
                    try { await api.cancelSettlement(household.householdId, createdSettlementId); } catch (_ignored) {}
                    throw uploadErr;
                }
                toast.success('UPI payment & proof submitted! Waiting for receiver verification.');
            } else {
                toast.success('Cash payment recorded as Pending! Waiting for receiver approval.');
            }
            window.location.href = 'settlements.html';
        } catch (err) {
            const mapped = fmt.applyFieldErrors(formEl, err, {
                transactionRef: { inputId: 'pay-ref', errorId: 'err-pay-ref' },
                paidDate: { inputId: 'pay-date', errorId: 'err-pay-date' },
                proofFile: { errorId: 'err-proof' }
            });
            alertEl.innerHTML = `<div class="alert alert-danger">${icons.get('alert')}<span>${fmt.escapeHtml(mapped ? (err.message || 'Please fix the highlighted fields.') : fmt.formatErrorSummary(err))}</span></div>`;
            btn.disabled = false;
            btn.innerHTML = `${icons.get('check')} <span>Confirm payment</span>`;
        }
    });

    syncMethodUi();
})();
