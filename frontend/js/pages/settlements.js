/* ============================================================================
 * SplitSphere — Settlements Dashboard & Payment Proof Workflow
 * Simplified terminology: Net Balance, You Owe, You Are Owed, Unpaid Amount.
 * Transaction Optimization removed from the normal user interface while core
 * direct pairwise obligations and settlement verification remain intact.
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const layout = window.SplitSphereLayout;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    document.getElementById('go-settle-up-btn').innerHTML = `${icons.get('swap')} <span>Record payment</span>`;

    const ctx = await layout.init({ activePage: 'settlements', breadcrumb: 'Settlements', showMonthSwitcher: true });
    if (!ctx) return;

    const { session, household } = ctx;
    let latestObligations = { openSplits: [], pairwiseSummary: [], memberBalances: [] };

    function openMemberDetailsModal(userId, userName) {
        const owes = (latestObligations.openSplits || []).filter((s) => s.debtorUserId === userId && Number(s.officialOutstanding) > 0);
        const owed = (latestObligations.openSplits || []).filter((s) => s.creditorUserId === userId && Number(s.officialOutstanding) > 0);

        const renderSplits = (list, label) => {
            if (!list.length) return `<p class="text-xs text-subtle mb-3">${fmt.escapeHtml(label)}: None</p>`;
            return `
                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">${fmt.escapeHtml(label)}</div>
                <div class="table-wrap mb-4">
                    <table class="data-table" style="min-width:420px;">
                        <thead><tr><th>Expense</th><th>Counterparty</th><th class="text-right">Unpaid</th></tr></thead>
                        <tbody>
                            ${list.map((s) => `
                                <tr>
                                    <td><div class="font-semibold">${fmt.escapeHtml(s.description)}</div><div class="text-xs text-subtle">${fmt.fullDate(s.expenseDate)}</div></td>
                                    <td class="text-muted">${fmt.escapeHtml(label.includes('Owes') ? fmt.firstName(s.creditorName) : fmt.firstName(s.debtorName))}</td>
                                    <td class="text-right font-bold tabular-nums">${fmt.currency(s.officialOutstanding)}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table>
                </div>
            `;
        };

        const handle = modal.open({
            title: `${fmt.firstName(userName)}'s unpaid expense details`,
            subtitle: 'Breakdown of open shared expense splits',
            size: 'lg',
            bodyHtml: `${renderSplits(owes, 'Owes others')}${renderSplits(owed, 'Owed by others')}`,
            footerHtml: `<button type="button" class="btn btn-secondary" id="det-close-btn">Close</button>`
        });
        handle.el.querySelector('#det-close-btn').addEventListener('click', () => handle.close());
    }

    function openUploadProofModal(settlement) {
        let selectedFile = null;
        let previewUrl = null;

        const revokePreview = () => {
            if (previewUrl) {
                URL.revokeObjectURL(previewUrl);
                previewUrl = null;
            }
        };

        const handle = modal.open({
            title: settlement.status === 'REJECTED' ? 'Re-upload payment proof' : 'Upload payment proof',
            subtitle: `${fmt.currency(settlement.amount)} to ${fmt.firstName(settlement.payeeName)}`,
            bodyHtml: `
                <div id="proof-err"></div>
                <p class="text-xs text-muted mb-3">
                    Accepted formats: <strong>JPG, JPEG, PNG, or PDF</strong> (max <strong>5 MB</strong>).
                    Uploading proof marks this payment as <strong>Pending Verification</strong> — it is only marked Verified after the receiver approves it.
                </p>

                <input type="file" id="proof-file-input" class="hidden" accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf">

                <div id="proof-picker-empty" class="file-dropzone">
                    <span class="icon-tile">${icons.get('upload')}</span>
                    <div class="font-semibold text-sm">Select receipt screenshot or PDF</div>
                    <div class="text-xs text-subtle">Click the button below or drop your file here</div>
                    <button type="button" class="btn btn-primary btn-sm mt-2" id="proof-choose-btn">${icons.get('upload')} Upload Payment Proof</button>
                </div>

                <div id="proof-preview-area" class="proof-preview-card hidden">
                    <div class="flex items-center justify-between gap-2 flex-wrap">
                        <div class="min-w-0">
                            <div class="text-sm font-bold truncate" id="proof-selected-name">—</div>
                            <div class="text-xs text-subtle" id="proof-selected-meta">—</div>
                        </div>
                        <div class="flex gap-2">
                            <button type="button" class="btn btn-sm btn-secondary" id="proof-replace-btn">Replace</button>
                            <button type="button" class="btn btn-sm btn-danger" id="proof-remove-btn">Remove</button>
                        </div>
                    </div>
                    <div id="proof-visual-preview" class="flex justify-center"></div>
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="proof-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="proof-submit" disabled>${icons.get('upload')} <span>Submit proof</span></button>
            `,
            onClose: revokePreview
        });

        const input = handle.el.querySelector('#proof-file-input');
        const emptyBox = handle.el.querySelector('#proof-picker-empty');
        const chooseBtn = handle.el.querySelector('#proof-choose-btn');
        const previewArea = handle.el.querySelector('#proof-preview-area');
        const selectedName = handle.el.querySelector('#proof-selected-name');
        const selectedMeta = handle.el.querySelector('#proof-selected-meta');
        const visualPreview = handle.el.querySelector('#proof-visual-preview');
        const replaceBtn = handle.el.querySelector('#proof-replace-btn');
        const removeBtn = handle.el.querySelector('#proof-remove-btn');
        const submit = handle.el.querySelector('#proof-submit');
        const errEl = handle.el.querySelector('#proof-err');

        function clearSelected() {
            revokePreview();
            selectedFile = null;
            input.value = '';
            visualPreview.innerHTML = '';
            previewArea.classList.add('hidden');
            emptyBox.classList.remove('hidden');
            submit.disabled = true;
        }

        function acceptFile(file) {
            errEl.innerHTML = '';
            if (!file) {
                clearSelected();
                return;
            }
            const check = fmt.validateFile(file);
            if (!check.valid) {
                clearSelected();
                errEl.innerHTML = `<div class="alert alert-danger mb-3">${icons.get('alert')}<span>${fmt.escapeHtml(check.message)}</span></div>`;
                return;
            }
            revokePreview();
            selectedFile = file;
            selectedName.textContent = file.name;
            selectedMeta.textContent = `${Math.max(1, Math.round(file.size / 1024))} KB · ${file.type || file.name.split('.').pop().toUpperCase()}`;

            if ((file.type && file.type.startsWith('image/')) || /\.(jpe?g|png)$/i.test(file.name)) {
                previewUrl = URL.createObjectURL(file);
                visualPreview.innerHTML = `<img src="${previewUrl}" alt="Selected proof preview" class="proof-preview-img">`;
            } else {
                visualPreview.innerHTML = `<div class="proof-file-badge">${icons.get('file')} <span class="text-sm font-semibold">PDF document ready to upload</span></div>`;
            }

            emptyBox.classList.add('hidden');
            previewArea.classList.remove('hidden');
            submit.disabled = false;
        }

        chooseBtn.addEventListener('click', (e) => { e.stopPropagation(); input.click(); });
        emptyBox.addEventListener('click', () => input.click());
        replaceBtn.addEventListener('click', () => input.click());
        removeBtn.addEventListener('click', clearSelected);

        emptyBox.addEventListener('dragover', (e) => { e.preventDefault(); emptyBox.classList.add('is-dragover'); });
        emptyBox.addEventListener('dragleave', () => emptyBox.classList.remove('is-dragover'));
        emptyBox.addEventListener('drop', (e) => {
            e.preventDefault();
            emptyBox.classList.remove('is-dragover');
            const f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
            acceptFile(f);
        });

        input.addEventListener('change', () => acceptFile(input.files[0]));
        handle.el.querySelector('#proof-cancel').addEventListener('click', () => handle.close());

        submit.addEventListener('click', async () => {
            if (!selectedFile) return;
            errEl.innerHTML = '';
            submit.disabled = true;
            submit.innerHTML = `<span>Uploading…</span>`;
            try {
                await api.uploadProof(settlement.settlementId, selectedFile);
                toast.success('Payment proof uploaded! Waiting for receiver verification.');
                handle.close();
                await loadAll();
                layout.refreshUnreadBadge();
            } catch (err) {
                errEl.innerHTML = `<div class="alert alert-danger mb-3">${icons.get('alert')}<span>${fmt.escapeHtml(fmt.formatErrorSummary(err))}</span></div>`;
                submit.disabled = false;
                submit.innerHTML = `${icons.get('upload')} <span>Submit proof</span>`;
            }
        });
    }

    function openRejectModal(settlement) {
        const handle = modal.open({
            title: 'Reject payment proof',
            subtitle: `${fmt.currency(settlement.amount)} from ${fmt.firstName(settlement.payerName)}`,
            size: 'sm',
            bodyHtml: `
                <div class="form-group">
                    <label class="form-label" for="reject-note">Reason for rejection</label>
                    <textarea class="form-control" id="reject-note" placeholder="e.g. Amount does not match or screenshot is blurry"></textarea>
                    <div class="form-error" id="err-reject-note"></div>
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="rej-cancel">Cancel</button>
                <button type="button" class="btn btn-danger" id="rej-confirm">Reject payment</button>
            `
        });

        handle.el.querySelector('#rej-cancel').addEventListener('click', () => handle.close());
        handle.el.querySelector('#rej-confirm').addEventListener('click', async () => {
            const note = handle.el.querySelector('#reject-note').value.trim();
            const errEl = handle.el.querySelector('#err-reject-note');
            errEl.textContent = '';
            if (!note) {
                errEl.textContent = 'Please enter a reason for rejection.';
                return;
            }
            try {
                await api.rejectSettlement(household.householdId, settlement.settlementId, { reviewNote: note });
                toast.success('Settlement rejected. Payer can re-upload proof.');
                handle.close();
                await loadAll();
                layout.refreshUnreadBadge();
            } catch (err) {
                toast.error(fmt.formatErrorSummary(err));
            }
        });
    }

    async function openSettlementDetailModal(settlementId) {
        let st;
        try {
            const res = await api.getSettlement(household.householdId, settlementId);
            st = res.data;
        } catch (err) {
            toast.error(fmt.formatErrorSummary(err));
            return;
        }

        const isPayer = st.payerId === session.userId;
        const isPayee = st.payeeId === session.userId;

        const allocsHtml = (st.allocations || []).map((a) => `
            <tr>
                <td>${fmt.escapeHtml(a.expenseDescription)}</td>
                <td class="text-right tabular-nums font-semibold">${fmt.currency(a.allocatedAmount)}</td>
                <td>${fmt.statusBadge(a.allocationStatus || a.status)}</td>
            </tr>
        `).join('');

        const canViewProofs = isPayer || isPayee;
        const proofsHtml = st.paymentMethod === 'CASH' && (!st.proofs || !st.proofs.length)
            ? '<div class="card-soft text-xs text-muted">Cash payment — no proof file required. Receiver approval is still required to mark this payment as Verified.</div>'
            : !canViewProofs
            ? '<p class="text-xs text-subtle">Payment proofs are private to the payer and receiver.</p>'
            : !st.proofs || !st.proofs.length
                ? `<div class="card-soft text-xs text-muted">No proof uploaded yet.${isPayer && (st.status === 'AWAITING_PROOF' || st.status === 'REJECTED') ? ' Click <strong>Upload Payment Proof</strong> below to attach your receipt.' : ''}</div>`
                : st.proofs.map((p) => {
                    const name = p.originalFilename || p.fileName || 'proof';
                    const isImg = p.mimeType && p.mimeType.startsWith('image/');
                    const viewUrl = p.mockDataUrl || (!api.isMock() ? api.proofFileUrl(p.proofId, false) : '');
                    const dlUrl = p.mockDataUrl || (!api.isMock() ? api.proofFileUrl(p.proofId, true) : '');
                    const statusText = p.reviewStatus === 'PENDING'
                        ? '<span class="badge badge-warning">Pending verification</span>'
                        : fmt.statusBadge(p.reviewStatus);
                    return `
                        <div class="card-soft flex items-start justify-between gap-3 flex-wrap mb-2">
                            <div class="flex-1 min-w-0">
                                <div class="text-sm font-semibold truncate">v${p.versionNo} · ${fmt.escapeHtml(name)}</div>
                                <div class="text-xs text-subtle">${Math.max(1, Math.round((p.fileSizeBytes || 0) / 1024))} KB · ${fmt.dateTime(p.uploadedAt)}</div>
                                ${viewUrl && isImg ? `<img src="${viewUrl}" alt="Payment proof v${p.versionNo}" class="proof-preview-img mt-2" style="max-height:150px;">` : ''}
                            </div>
                            <div class="flex flex-col items-end gap-2">
                                ${statusText}
                                ${viewUrl ? `<a class="btn btn-sm btn-soft" href="${viewUrl}" target="_blank" rel="noopener">View</a>` : ''}
                                ${dlUrl ? `<a class="btn btn-sm btn-secondary" href="${dlUrl}" download="${fmt.escapeHtml(name)}" target="_blank" rel="noopener">${icons.get('download')} Download</a>` : ''}
                            </div>
                        </div>
                    `;
                }).join('');

        const handle = modal.open({
            title: `Payment #${st.settlementId}`,
            subtitle: `${fmt.firstName(st.payerName)} → ${fmt.firstName(st.payeeName)} · ${fmt.paymentMethodLabel(st.paymentMethod)}`,
            size: 'lg',
            bodyHtml: `
                <div class="card-soft flex items-center justify-between gap-3 flex-wrap mb-4">
                    <div>
                        <div class="text-xs text-subtle">Amount</div>
                        <div class="font-bold tabular-nums" style="font-size:1.5rem;">${fmt.currency(st.amount)}</div>
                    </div>
                    <div class="text-right">
                        ${fmt.statusBadge(st.status)}
                        <div class="text-xs text-subtle mt-1">${fmt.fullDate(st.paidDate)}</div>
                    </div>
                </div>
                ${st.transactionRef ? `<p class="text-xs text-muted mb-2"><strong>Reference / UTR:</strong> <span class="font-mono">${fmt.escapeHtml(st.transactionRef)}</span></p>` : ''}
                ${st.payerNotes ? `<p class="text-xs text-muted mb-2"><strong>Payer notes:</strong> ${fmt.escapeHtml(st.payerNotes)}</p>` : ''}
                ${st.reviewNote ? `<div class="alert ${st.status === 'REJECTED' ? 'alert-danger' : 'alert-success'} mb-3">${icons.get('info')}<span><strong>Review note:</strong> ${fmt.escapeHtml(st.reviewNote)}</span></div>` : ''}

                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Linked expenses</div>
                <div class="table-wrap mb-4">
                    <table class="data-table" style="min-width:400px;">
                        <thead><tr><th>Expense</th><th class="text-right">Amount</th><th>Status</th></tr></thead>
                        <tbody>${allocsHtml}</tbody>
                    </table>
                </div>

                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Payment proof history</div>
                ${proofsHtml}
            `,
            footerHtml: `
                ${isPayer && st.status === 'AWAITING_PROOF' ? `<button type="button" class="btn btn-danger" id="sd-cancel">Cancel payment</button>` : ''}
                ${isPayer && (st.status === 'AWAITING_PROOF' || st.status === 'REJECTED') ? `<button type="button" class="btn btn-primary" id="sd-upload">${icons.get('upload')} ${st.status === 'REJECTED' ? 'Re-upload proof' : 'Upload Payment Proof'}</button>` : ''}
                ${isPayee && st.status === 'PENDING' ? `<button type="button" class="btn btn-danger" id="sd-reject">Reject</button><button type="button" class="btn btn-success" id="sd-verify">Verify payment</button>` : ''}
                <button type="button" class="btn btn-secondary" id="sd-close">Close</button>
            `
        });

        handle.el.querySelector('#sd-close').addEventListener('click', () => handle.close());
        const up = handle.el.querySelector('#sd-upload');
        if (up) up.addEventListener('click', () => { handle.close(); openUploadProofModal(st); });

        const cancelBtn = handle.el.querySelector('#sd-cancel');
        if (cancelBtn) {
            cancelBtn.addEventListener('click', async () => {
                const okC = await modal.confirm({ title: 'Cancel payment?', message: 'The linked expense amounts will become unpaid again.', confirmText: 'Cancel payment', danger: true });
                if (!okC) return;
                try {
                    await api.cancelSettlement(household.householdId, st.settlementId);
                    toast.success('Payment cancelled.');
                    handle.close();
                    await loadAll();
                } catch (err) {
                    toast.error(fmt.formatErrorSummary(err));
                }
            });
        }

        const verifyBtn = handle.el.querySelector('#sd-verify');
        if (verifyBtn) {
            verifyBtn.addEventListener('click', async () => {
                try {
                    await api.verifySettlement(household.householdId, st.settlementId);
                    toast.success('Payment verified! Balances updated.');
                    handle.close();
                    await loadAll();
                    layout.refreshUnreadBadge();
                } catch (err) {
                    toast.error(fmt.formatErrorSummary(err));
                }
            });
        }

        const rejBtn = handle.el.querySelector('#sd-reject');
        if (rejBtn) rejBtn.addEventListener('click', () => { handle.close(); openRejectModal(st); });
    }

    function renderSettlementTable(list, targetEl, emptyTitle, emptySubtitle) {
        if (!list.length) {
            targetEl.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('receipt')}</span><div class="font-semibold">${fmt.escapeHtml(emptyTitle)}</div><p class="text-xs text-subtle">${fmt.escapeHtml(emptySubtitle)}</p></div>`;
            return;
        }
        targetEl.innerHTML = `
            <div class="table-wrap">
                <table class="data-table">
                    <thead><tr><th>Payment</th><th>Method</th><th>Date</th><th class="text-right">Amount</th><th>Status</th><th class="text-right">Actions</th></tr></thead>
                    <tbody>
                        ${list.map((s) => {
                            const isPayer = s.payerId === session.userId;
                            const isPayee = s.payeeId === session.userId;
                            const actions = [];
                            if (isPayer && (s.status === 'AWAITING_PROOF' || s.status === 'REJECTED')) {
                                actions.push(`<button type="button" class="btn btn-sm btn-primary" data-upload-id="${s.settlementId}">${icons.get('upload')} ${s.status === 'REJECTED' ? 'Re-upload proof' : 'Upload payment proof'}</button>`);
                            }
                            if (isPayee && s.status === 'PENDING') {
                                actions.push(`<button type="button" class="btn btn-sm btn-success" data-verify-id="${s.settlementId}">Approve</button>`);
                                actions.push(`<button type="button" class="btn btn-sm btn-danger" data-reject-id="${s.settlementId}">Reject</button>`);
                            }
                            actions.push(`<button type="button" class="btn btn-sm btn-secondary" data-detail-id="${s.settlementId}">${isPayee && s.status === 'PENDING' && s.paymentMethod === 'UPI' ? 'View proof' : 'Details'}</button>`);
                            const isCash = s.paymentMethod === 'CASH';
                            const proofHint = s.status === 'PENDING'
                                ? (isCash ? 'Cash · awaiting receiver approval (no proof required)' : 'Proof submitted · awaiting receiver approval')
                                : s.status === 'AWAITING_PROOF'
                                    ? 'Proof not uploaded yet'
                                    : s.status === 'VERIFIED'
                                        ? 'Confirmed by receiver'
                                        : s.status === 'REJECTED'
                                            ? (isCash ? 'Rejected by receiver' : 'Rejected — needs new proof')
                                            : 'Cancelled';
                            const utrHtml = s.transactionRef
                                ? `<div class="text-xs text-muted font-mono">UTR: ${fmt.escapeHtml(s.transactionRef)}</div>`
                                : '';
                            return `
                                <tr>
                                    <td>
                                        <div class="font-semibold">${fmt.escapeHtml(fmt.firstName(s.payerName))} → ${fmt.escapeHtml(fmt.firstName(s.payeeName))}</div>
                                        ${utrHtml}
                                        <div class="text-xs text-subtle">${fmt.escapeHtml(proofHint)}</div>
                                    </td>
                                    <td class="text-muted">${fmt.escapeHtml(fmt.paymentMethodLabel(s.paymentMethod))}</td>
                                    <td class="text-muted" style="white-space:nowrap;">${fmt.fullDate(s.paidDate)}</td>
                                    <td class="text-right font-bold tabular-nums">${fmt.currency(s.amount)}</td>
                                    <td>${fmt.statusBadge(s.status)}</td>
                                    <td class="text-right"><div class="inline-flex gap-2 flex-wrap justify-end">${actions.join('')}</div></td>
                                </tr>
                            `;
                        }).join('')}
                    </tbody>
                </table>
            </div>
        `;
        targetEl.querySelectorAll('[data-detail-id]').forEach((b) => b.addEventListener('click', () => openSettlementDetailModal(Number(b.dataset.detailId))));
        targetEl.querySelectorAll('[data-upload-id]').forEach((b) => {
            b.addEventListener('click', () => {
                const s = list.find((x) => x.settlementId === Number(b.dataset.uploadId));
                if (s) openUploadProofModal(s);
            });
        });
        targetEl.querySelectorAll('[data-verify-id]').forEach((b) => {
            b.addEventListener('click', async () => {
                try {
                    await api.verifySettlement(household.householdId, Number(b.dataset.verifyId));
                    toast.success('Payment verified! Balances updated.');
                    await loadAll();
                    layout.refreshUnreadBadge();
                } catch (err) {
                    toast.error(fmt.formatErrorSummary(err));
                }
            });
        });
        targetEl.querySelectorAll('[data-reject-id]').forEach((b) => {
            b.addEventListener('click', () => {
                const s = list.find((x) => x.settlementId === Number(b.dataset.rejectId));
                if (s) openRejectModal(s);
            });
        });
    }

    async function loadAll() {
        try {
            const [obsRes, stRes] = await Promise.all([
                api.getObligations(household.householdId),
                api.listSettlements(household.householdId)
            ]);

            latestObligations = obsRes.data || { openSplits: [], pairwiseSummary: [], memberBalances: [] };
            const settlements = stRes.data || [];

            const pairwise = latestObligations.pairwiseSummary || [];
            const myBal = (latestObligations.memberBalances || []).find((b) => b.userId === session.userId);

            const youOwe = myBal
                ? Number(myBal.totalUserOwes || 0)
                : fmt.fromPaise(pairwise.filter((p) => p.fromUserId === session.userId).reduce((s, p) => s + fmt.toPaise(p.verifiedOutstanding), 0));
            const youAreOwed = myBal
                ? Number(myBal.totalOwedToUser || 0)
                : fmt.fromPaise(pairwise.filter((p) => p.toUserId === session.userId).reduce((s, p) => s + fmt.toPaise(p.verifiedOutstanding), 0));
            const netBalance = myBal
                ? Number(myBal.netBalance || 0)
                : fmt.fromPaise(fmt.toPaise(youAreOwed) - fmt.toPaise(youOwe));

            const householdUnpaidPaise = pairwise.reduce((s, p) => s + fmt.toPaise(p.verifiedOutstanding), 0);
            const householdPendingProofPaise = pairwise.reduce((s, p) => s + fmt.toPaise(p.pendingVerification), 0);

            document.getElementById('settle-kpis').innerHTML = `
                <div class="kpi-card is-featured">
                    <div class="kpi-top"><span class="kpi-label">You need to pay</span><span class="icon-tile icon-tile-sm icon-tile-white">${icons.get('arrowRight')}</span></div>
                    <div class="kpi-value ${youOwe > 0 ? 'text-danger' : ''}">${fmt.currency(youOwe)}</div>
                    <div class="kpi-meta">${youOwe > 0 ? 'Direct unpaid amount you owe' : 'Nothing due from you'}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">You will receive</span><span class="icon-tile icon-tile-sm">${icons.get('checkCircle')}</span></div>
                    <div class="kpi-value ${youAreOwed > 0 ? 'text-success' : ''}">${fmt.currency(youAreOwed)}</div>
                    <div class="kpi-meta">${youAreOwed > 0 ? 'Direct unpaid amount owed to you' : 'Nothing owed to you'}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">Unpaid in this flat</span><span class="icon-tile icon-tile-sm">${icons.get('swap')}</span></div>
                    <div class="kpi-value">${fmt.currency(fmt.fromPaise(householdUnpaidPaise))}</div>
                    <div class="kpi-meta">${householdPendingProofPaise > 0 ? `${fmt.currency(fmt.fromPaise(householdPendingProofPaise))} waiting verification` : 'Money not yet paid between flatmates'}</div>
                </div>
            `;

            document.getElementById('balance-explanation').innerHTML = `
                ${icons.get('info')}
                <div>
                    <div class="font-bold text-sm">How to read your balances</div>
                    <div class="text-xs text-muted mt-1">
                        Every figure comes directly from unpaid shared expense splits (minus verified payments and adjusted for any linked adjustments).
                        A payment is only deducted from <strong>Unpaid in this flat</strong> once the receiver verifies your proof.
                    </div>
                </div>
            `;

            // Direct pairwise "Who owes whom"
            const unpaidPairs = pairwise.filter((p) => Number(p.verifiedOutstanding) > 0 || Number(p.pendingVerification) > 0);
            document.getElementById('who-owes-badge').textContent = `${unpaidPairs.length} ${unpaidPairs.length === 1 ? 'balance' : 'balances'}`;
            document.getElementById('who-owes-badge').className = `badge ${unpaidPairs.length ? 'badge-danger' : 'badge-success'}`;

            const whoBody = document.getElementById('who-owes-body');
            if (!unpaidPairs.length) {
                whoBody.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('checkCircle')}</span><div class="font-semibold">All settled up!</div><p class="text-xs text-subtle">No unpaid balances remain in ${fmt.escapeHtml(household.householdName)}.</p></div>`;
            } else {
                whoBody.innerHTML = `
                    <div class="table-wrap">
                        <table class="data-table">
                            <thead><tr><th>From (Payer)</th><th>To (Receiver)</th><th class="text-right">Unpaid Amount</th><th class="text-right">Pending Verification</th><th class="text-right">Action</th></tr></thead>
                            <tbody>
                                ${unpaidPairs.map((p) => {
                                    const isMePayer = p.fromUserId === session.userId;
                                    const fromLabel = isMePayer ? `${fmt.firstName(p.fromName)} (you)` : fmt.firstName(p.fromName);
                                    const toLabel = p.toUserId === session.userId ? `${fmt.firstName(p.toName)} (you)` : fmt.firstName(p.toName);
                                    const actionBtn = isMePayer && Number(p.verifiedOutstanding) > 0
                                        ? `<a href="settle-up.html?payeeId=${p.toUserId}&amount=${p.verifiedOutstanding}" class="btn btn-sm btn-primary">Pay ${fmt.escapeHtml(fmt.firstName(p.toName))}</a>`
                                        : `<button type="button" class="btn btn-sm btn-secondary" data-view-member="${p.fromUserId}" data-view-name="${fmt.escapeHtml(p.fromName)}">View details</button>`;
                                    return `
                                        <tr>
                                            <td><div class="cell-with-icon">${fmt.avatarHtml(p.fromUserId, p.fromName, 'avatar-sm')}<span class="font-semibold">${fmt.escapeHtml(fromLabel)}</span></div></td>
                                            <td class="text-muted">${fmt.escapeHtml(toLabel)}</td>
                                            <td class="text-right font-bold tabular-nums">${fmt.currency(p.verifiedOutstanding)}</td>
                                            <td class="text-right tabular-nums text-muted">${Number(p.pendingVerification) > 0 ? fmt.currency(p.pendingVerification) : '—'}</td>
                                            <td class="text-right">${actionBtn}</td>
                                        </tr>
                                    `;
                                }).join('')}
                            </tbody>
                        </table>
                    </div>
                `;
                whoBody.querySelectorAll('[data-view-member]').forEach((btn) => {
                    btn.addEventListener('click', () => openMemberDetailsModal(Number(btn.dataset.viewMember), btn.dataset.viewName));
                });
            }

            // Separate pending vs completed settlements
            const pendingList = settlements.filter((s) => s.status === 'AWAITING_PROOF' || s.status === 'PENDING' || s.status === 'REJECTED');
            const completedList = settlements.filter((s) => s.status === 'VERIFIED' || s.status === 'CANCELLED');

            document.getElementById('pending-st-badge').textContent = `${pendingList.length} pending`;
            document.getElementById('completed-st-badge').textContent = `${completedList.filter((s) => s.status === 'VERIFIED').length} verified`;

            renderSettlementTable(
                pendingList,
                document.getElementById('settlements-pending-body'),
                'No pending payments',
                'Payments awaiting proof upload or receiver verification will appear here.'
            );
            renderSettlementTable(
                completedList,
                document.getElementById('settlements-completed-body'),
                'No completed payments yet',
                'Verified and cancelled payments will be tracked here for your records.'
            );
        } catch (err) {
            toast.error(fmt.formatErrorSummary(err));
        }
    }

    layout.onPeriodChange(loadAll);
    await loadAll();
})();
