/* ============================================================================
 * SplitSphere — Settlements, Proofs Verification & M5 Optimization Controller
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    document.getElementById('go-settle-up-btn').innerHTML = `${icons.get('swap')} <span>Settle up</span>`;

    const ctx = await layout.init({ activePage: 'settlements', breadcrumb: 'Settlements', showMonthSwitcher: true });
    if (!ctx) return;

    const { session, household } = ctx;
    let statusFilter = '';
    let latestObligations = { openSplits: [], pairwiseSummary: [] };
    let latestOptimization = null;

    function openMemberDetailsModal(userId, userName) {
        const owes = latestObligations.openSplits.filter((s) => s.debtorUserId === userId);
        const owed = latestObligations.openSplits.filter((s) => s.creditorUserId === userId);

        const renderSplits = (list, label) => {
            if (!list.length) return `<p class="text-xs text-subtle">${label}: None</p>`;
            return `
                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">${label}</div>
                <div class="table-wrap mb-4">
                    <table class="data-table" style="min-width:420px;">
                        <thead><tr><th>Expense</th><th>Counterparty</th><th class="text-right">Open</th></tr></thead>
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

        modal.open({
            title: `${fmt.firstName(userName)}'s balance details`,
            subtitle: 'Open split-level obligations',
            size: 'lg',
            bodyHtml: `${renderSplits(owes, 'Owes others')}${renderSplits(owed, 'Owed by others')}`,
            footerHtml: `<button type="button" class="btn btn-secondary" data-close-det>Close</button>`
        }).el.querySelector('[data-close-det]').addEventListener('click', (e) => {
            e.target.closest('.modal-backdrop').querySelector('[data-modal-close]').click();
        });
    }

    function openUploadProofModal(settlement) {
        const handle = modal.open({
            title: 'Upload payment proof',
            subtitle: `${fmt.currency(settlement.amount)} to ${fmt.firstName(settlement.payeeName)}`,
            bodyHtml: `
                <div id="proof-err"></div>
                <label class="file-dropzone" id="proof-dropzone">
                    <input type="file" id="proof-file-input" accept=".jpg,.jpeg,.png,.pdf,image/jpeg,image/png,application/pdf">
                    <span class="icon-tile">${icons.get('upload')}</span>
                    <div class="font-semibold text-sm" id="proof-file-label">Click to choose JPG, PNG, or PDF</div>
                    <div class="text-xs text-subtle">Max file size 5 MB · Transitions payment to Pending verification</div>
                </label>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="proof-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="proof-submit" disabled>Upload proof</button>
            `
        });

        let selectedFile = null;
        const input = handle.el.querySelector('#proof-file-input');
        const label = handle.el.querySelector('#proof-file-label');
        const submit = handle.el.querySelector('#proof-submit');
        const errEl = handle.el.querySelector('#proof-err');

        input.addEventListener('change', () => {
            errEl.innerHTML = '';
            const file = input.files[0];
            if (!file) { selectedFile = null; submit.disabled = true; return; }
            const check = fmt.validateFile(file);
            if (!check.valid) {
                errEl.innerHTML = `<div class="alert alert-danger mb-3">${icons.get('alert')}<span>${fmt.escapeHtml(check.message)}</span></div>`;
                selectedFile = null;
                submit.disabled = true;
                return;
            }
            selectedFile = file;
            label.textContent = `${file.name} (${Math.max(1, Math.round(file.size / 1024))} KB)`;
            submit.disabled = false;
        });

        handle.el.querySelector('#proof-cancel').addEventListener('click', () => handle.close());
        submit.addEventListener('click', async () => {
            if (!selectedFile) return;
            submit.disabled = true;
            try {
                await api.uploadProof(settlement.settlementId, selectedFile);
                toast.success('Proof uploaded! Waiting for payee verification.');
                handle.close();
                await loadAll();
                layout.refreshUnreadBadge();
            } catch (err) {
                errEl.innerHTML = `<div class="alert alert-danger mb-3">${icons.get('alert')}<span>${fmt.escapeHtml(err.message)}</span></div>`;
                submit.disabled = false;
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
            if (!note) {
                toast.warning('Please enter a reason for rejection.');
                return;
            }
            try {
                await api.rejectSettlement(household.householdId, settlement.settlementId, { reviewNote: note });
                toast.success('Settlement rejected. Payer can re-upload proof.');
                handle.close();
                await loadAll();
                layout.refreshUnreadBadge();
            } catch (err) {
                toast.error(err.message);
            }
        });
    }

    async function openSettlementDetailModal(settlementId) {
        let st;
        try {
            const res = await api.getSettlement(household.householdId, settlementId);
            st = res.data;
        } catch (err) {
            toast.error(err.message);
            return;
        }

        const isPayer = st.payerId === session.userId;
        const isPayee = st.payeeId === session.userId;

        const allocsHtml = (st.allocations || []).map((a) => `
            <tr>
                <td>${fmt.escapeHtml(a.expenseDescription)}</td>
                <td><span class="badge badge-lavender" style="font-size:10px;">${fmt.escapeHtml(a.allocationRole)}</span></td>
                <td class="text-right tabular-nums font-semibold">${fmt.currency(a.allocatedAmount)}</td>
                <td>${fmt.statusBadge(a.status)}</td>
            </tr>
        `).join('');

        const canViewProofs = isPayer || isPayee;
        const proofsHtml = !canViewProofs
            ? '<p class="text-xs text-subtle">Payment proofs are private to the payer and payee.</p>'
            : !st.proofs || !st.proofs.length
                ? '<p class="text-xs text-subtle">No proofs uploaded yet.</p>'
                : st.proofs.map((p) => `
                    <div class="card-soft flex items-start justify-between gap-3 flex-wrap mb-2">
                        <div>
                            <div class="text-sm font-semibold">v${p.versionNo} · ${fmt.escapeHtml(p.fileName)}</div>
                            <div class="text-xs text-subtle">${Math.max(1, Math.round((p.fileSizeBytes || 0) / 1024))} KB · ${fmt.dateTime(p.uploadedAt)}</div>
                            ${p.mockDataUrl && p.mimeType.startsWith('image/') ? `<img src="${p.mockDataUrl}" alt="Payment proof" style="margin-top:8px;max-height:140px;border-radius:8px;border:1px solid var(--color-border);">` : ''}
                        </div>
                        <div class="flex flex-col items-end gap-2">
                            ${fmt.statusBadge(p.reviewStatus)}
                            ${p.mockDataUrl ? `<a class="btn btn-sm btn-secondary" href="${p.mockDataUrl}" download="${fmt.escapeHtml(p.fileName)}">${icons.get('download')} Download</a>` : (!api.isMock() ? `<a class="btn btn-sm btn-secondary" href="${api.proofFileUrl(p.proofId, true)}" target="_blank">${icons.get('download')} Download</a>` : '')}
                        </div>
                    </div>
                `).join('');

        const handle = modal.open({
            title: `Settlement #${st.settlementId}`,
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
                        <div class="text-xs text-subtle mt-1">${fmt.fullDate(st.paidDate)} · ${fmt.escapeHtml(st.sourceType)}</div>
                    </div>
                </div>
                ${st.transactionRef ? `<p class="text-xs text-muted mb-2"><strong>Ref:</strong> <span class="font-mono">${fmt.escapeHtml(st.transactionRef)}</span></p>` : ''}
                ${st.payerNotes ? `<p class="text-xs text-muted mb-2"><strong>Payer notes:</strong> ${fmt.escapeHtml(st.payerNotes)}</p>` : ''}
                ${st.reviewNote ? `<div class="alert ${st.status === 'REJECTED' ? 'alert-danger' : 'alert-success'} mb-3">${icons.get('info')}<span><strong>Review note:</strong> ${fmt.escapeHtml(st.reviewNote)}</span></div>` : ''}

                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Split-level allocations</div>
                <div class="table-wrap mb-4">
                    <table class="data-table" style="min-width:420px;">
                        <thead><tr><th>Expense</th><th>Role</th><th class="text-right">Amount</th><th>Status</th></tr></thead>
                        <tbody>${allocsHtml}</tbody>
                    </table>
                </div>

                <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Proof version history</div>
                ${proofsHtml}
            `,
            footerHtml: `
                ${isPayer && st.status === 'AWAITING_PROOF' ? `<button type="button" class="btn btn-danger" id="sd-cancel">Cancel payment</button>` : ''}
                ${isPayer && (st.status === 'AWAITING_PROOF' || st.status === 'REJECTED') ? `<button type="button" class="btn btn-primary" id="sd-upload">${icons.get('upload')} Upload proof</button>` : ''}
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
                const okC = await modal.confirm({ title: 'Cancel settlement?', message: 'Reserved allocations will be released.', confirmText: 'Cancel payment', danger: true });
                if (!okC) return;
                try {
                    await api.cancelSettlement(household.householdId, st.settlementId);
                    toast.success('Settlement cancelled.');
                    handle.close();
                    await loadAll();
                } catch (err) {
                    toast.error(err.message);
                }
            });
        }

        const verifyBtn = handle.el.querySelector('#sd-verify');
        if (verifyBtn) {
            verifyBtn.addEventListener('click', async () => {
                try {
                    await api.verifySettlement(household.householdId, st.settlementId);
                    toast.success('Payment verified!');
                    handle.close();
                    await loadAll();
                    layout.refreshUnreadBadge();
                } catch (err) {
                    toast.error(err.message);
                }
            });
        }

        const rejBtn = handle.el.querySelector('#sd-reject');
        if (rejBtn) rejBtn.addEventListener('click', () => { handle.close(); openRejectModal(st); });
    }

    async function loadAll() {
        const period = storage.getPeriod();
        document.getElementById('settle-subtitle').textContent = `See who owes whom and record payments for ${fmt.monthName(period.month)}.`;

        try {
            const [memRes, expRes, obsRes, optRes, stRes] = await Promise.all([
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.getObligations(household.householdId),
                api.getOptimization(household.householdId),
                api.listSettlements(household.householdId, statusFilter ? { status: statusFilter } : {})
            ]);

            const members = memRes.data || [];
            const expenses = expRes.data || [];
            latestObligations = obsRes.data || { openSplits: [], pairwiseSummary: [] };
            latestOptimization = optRes.data;
            const settlements = stRes.data || [];

            const transfers = latestOptimization.optimizedTransfers || [];
            const totalOutstandingPaise = transfers.reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
            const myOutPaise = transfers.filter((t) => t.fromUserId === session.userId).reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
            const myInPaise = transfers.filter((t) => t.toUserId === session.userId).reduce((s, t) => s + fmt.toPaise(t.suggestedAmount), 0);
            const myNet = myInPaise - myOutPaise;

            const monthTotalPaise = expenses.reduce((s, e) => s + fmt.toPaise(e.totalAmount), 0);
            const splitPerPerson = fmt.fromPaise(Math.round(monthTotalPaise / Math.max(1, members.length)));

            document.getElementById('settle-kpis').innerHTML = `
                <div class="kpi-card is-featured">
                    <div class="kpi-top"><span class="kpi-label">Your balance</span><span class="icon-tile icon-tile-sm icon-tile-white">${icons.get('wallet')}</span></div>
                    <div class="kpi-value">${fmt.currency(fmt.fromPaise(Math.abs(myNet)))}</div>
                    <div class="kpi-meta">${myNet < 0 ? 'You owe' : myNet > 0 ? "You're owed" : 'All settled up'}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">Total outstanding</span><span class="icon-tile icon-tile-sm">${icons.get('swap')}</span></div>
                    <div class="kpi-value">${fmt.currency(fmt.fromPaise(totalOutstandingPaise))}</div>
                    <div class="kpi-meta">Across ${transfers.length} pending ${transfers.length === 1 ? 'settlement' : 'settlements'}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-top"><span class="kpi-label">Split per person</span><span class="icon-tile icon-tile-sm">${icons.get('users')}</span></div>
                    <div class="kpi-value">${fmt.currency(splitPerPerson)}</div>
                    <div class="kpi-meta">${fmt.currency(fmt.fromPaise(monthTotalPaise))} split equally in ${fmt.monthName(period.month)}</div>
                </div>
            `;

            // Who owes whom
            document.getElementById('who-owes-subtitle').textContent = `${fmt.monthLabel(period.year, period.month)} · ${household.householdName}`;
            document.getElementById('who-owes-badge').textContent = `${transfers.length} pending`;
            document.getElementById('who-owes-badge').className = `badge ${transfers.length ? 'badge-danger' : 'badge-success'}`;

            const whoBody = document.getElementById('who-owes-body');
            if (!transfers.length) {
                whoBody.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('checkCircle')}</span><div class="font-semibold">All settled up!</div><p class="text-xs text-subtle">No open balances remain in ${fmt.escapeHtml(household.householdName)}.</p></div>`;
            } else {
                whoBody.innerHTML = `
                    <div class="table-wrap">
                        <table class="data-table">
                            <thead><tr><th>From</th><th>To</th><th class="text-right">Amount</th><th>Status</th><th class="text-right">Action</th></tr></thead>
                            <tbody>
                                ${transfers.map((t, idx) => {
                                    const isMePayer = t.fromUserId === session.userId;
                                    const fromLabel = isMePayer ? `${fmt.firstName(t.fromName)} (you)` : fmt.firstName(t.fromName);
                                    const toLabel = t.toUserId === session.userId ? `${fmt.firstName(t.toName)} (you)` : fmt.firstName(t.toName);
                                    const actionBtn = isMePayer
                                        ? `<a href="settle-up.html?payeeId=${t.toUserId}&amount=${t.suggestedAmount}&source=OPTIMIZED&optIndex=${idx}" class="btn btn-sm btn-primary">Pay ${fmt.escapeHtml(fmt.firstName(t.toName))}</a>`
                                        : `<button type="button" class="btn btn-sm btn-secondary" data-view-member="${t.fromUserId}" data-view-name="${fmt.escapeHtml(t.fromName)}">View ${fmt.escapeHtml(fmt.firstName(t.fromName))} details</button>`;
                                    return `
                                        <tr>
                                            <td><div class="cell-with-icon">${fmt.avatarHtml(t.fromUserId, t.fromName, 'avatar-sm')}<span class="font-semibold">${fmt.escapeHtml(fromLabel)}</span></div></td>
                                            <td class="text-muted">${fmt.escapeHtml(toLabel)}</td>
                                            <td class="text-right font-bold tabular-nums">${fmt.currency(t.suggestedAmount)}</td>
                                            <td><span class="badge badge-danger">Pending</span></td>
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

            // Explanation banner
            document.getElementById('balance-explanation').innerHTML = `
                ${icons.get('info')}
                <div>
                    <div class="font-bold text-sm">How the balances are calculated</div>
                    <div class="text-xs text-muted mt-1">
                        Open balances are computed dynamically from every non-deleted expense split minus verified settlement allocations.
                        ${latestOptimization.zeroSumVerified ? 'Zero-sum invariant verified across all flatmates.' : ''}
                    </div>
                </div>
            `;

            // Recorded settlements
            const recBody = document.getElementById('settlements-records-body');
            if (!settlements.length) {
                recBody.innerHTML = `<div class="empty-state"><span class="icon-tile">${icons.get('receipt')}</span><div class="font-semibold">No settlements found</div><p class="text-xs text-subtle">Try another filter or click "Settle up" to record a payment.</p></div>`;
            } else {
                recBody.innerHTML = `
                    <div class="table-wrap">
                        <table class="data-table">
                            <thead><tr><th>Payment</th><th>Method</th><th>Date</th><th class="text-right">Amount</th><th>Status</th><th class="text-right">Actions</th></tr></thead>
                            <tbody>
                                ${settlements.map((s) => {
                                    const isPayer = s.payerId === session.userId;
                                    const isPayee = s.payeeId === session.userId;
                                    const actions = [];
                                    if (isPayer && (s.status === 'AWAITING_PROOF' || s.status === 'REJECTED')) {
                                        actions.push(`<button type="button" class="btn btn-sm btn-primary" data-upload-id="${s.settlementId}">Upload proof</button>`);
                                    }
                                    if (isPayee && s.status === 'PENDING') {
                                        actions.push(`<button type="button" class="btn btn-sm btn-success" data-verify-id="${s.settlementId}">Verify</button>`);
                                    }
                                    actions.push(`<button type="button" class="btn btn-sm btn-secondary" data-detail-id="${s.settlementId}">Details</button>`);
                                    return `
                                        <tr>
                                            <td>
                                                <div class="font-semibold">${fmt.escapeHtml(fmt.firstName(s.payerName))} → ${fmt.escapeHtml(fmt.firstName(s.payeeName))}</div>
                                                <div class="text-xs text-subtle">${s.allocations.length} ${s.allocations.length === 1 ? 'allocation' : 'allocations'} · ${fmt.escapeHtml(s.sourceType)}</div>
                                            </td>
                                            <td class="text-muted">${fmt.escapeHtml(fmt.paymentMethodLabel(s.paymentMethod))}</td>
                                            <td class="text-muted" style="white-space:nowrap;">${fmt.fullDate(s.paidDate)}</td>
                                            <td class="text-right font-bold tabular-nums">${fmt.currency(s.amount)}</td>
                                            <td>${fmt.statusBadge(s.status)}</td>
                                            <td class="text-right"><div class="inline-flex gap-2">${actions.join('')}</div></td>
                                        </tr>
                                    `;
                                }).join('')}
                            </tbody>
                        </table>
                    </div>
                `;
                recBody.querySelectorAll('[data-detail-id]').forEach((b) => b.addEventListener('click', () => openSettlementDetailModal(Number(b.dataset.detailId))));
                recBody.querySelectorAll('[data-upload-id]').forEach((b) => {
                    b.addEventListener('click', () => {
                        const s = settlements.find((x) => x.settlementId === Number(b.dataset.uploadId));
                        if (s) openUploadProofModal(s);
                    });
                });
                recBody.querySelectorAll('[data-verify-id]').forEach((b) => {
                    b.addEventListener('click', async () => {
                        try {
                            await api.verifySettlement(household.householdId, Number(b.dataset.verifyId));
                            toast.success('Payment verified!');
                            await loadAll();
                            layout.refreshUnreadBadge();
                        } catch (err) {
                            toast.error(err.message);
                        }
                    });
                });
            }

            // M5 Optimization comparison
            const opt = latestOptimization;
            document.getElementById('opt-savings-badge').textContent = opt.transactionsSaved > 0
                ? `${opt.transactionsSaved} fewer ${opt.transactionsSaved === 1 ? 'transfer' : 'transfers'}`
                : 'Optimal count';
            document.getElementById('opt-body').innerHTML = `
                <div class="grid-equal-2">
                    <div>
                        <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Raw pairwise debts (${opt.rawTransactionCount})</div>
                        <div class="flex flex-col gap-2">
                            ${opt.rawTransfers.length ? opt.rawTransfers.map((r) => `
                                <div class="opt-transfer-card">
                                    <span class="text-sm">${fmt.escapeHtml(fmt.firstName(r.fromName))} → ${fmt.escapeHtml(fmt.firstName(r.toName))}</span>
                                    <span class="font-bold tabular-nums">${fmt.currency(r.amount)}</span>
                                </div>
                            `).join('') : '<p class="text-xs text-subtle">No raw debts.</p>'}
                        </div>
                    </div>
                    <div>
                        <div class="text-xs font-bold text-subtle mb-2" style="text-transform:uppercase;letter-spacing:0.06em;">Optimized plan (${opt.optimizedTransactionCount})</div>
                        <div class="flex flex-col gap-2">
                            ${opt.optimizedTransfers.length ? opt.optimizedTransfers.map((t, i) => `
                                <div class="opt-transfer-card is-suggested">
                                    <div>
                                        <div class="text-sm font-bold">${fmt.escapeHtml(fmt.firstName(t.fromName))} → ${fmt.escapeHtml(fmt.firstName(t.toName))}</div>
                                        <div class="text-xs text-subtle">${t.suggestedAllocations.length} suggested allocations</div>
                                    </div>
                                    <div class="flex items-center gap-2">
                                        <span class="font-bold tabular-nums">${fmt.currency(t.suggestedAmount)}</span>
                                        ${t.fromUserId === session.userId ? `<a href="settle-up.html?payeeId=${t.toUserId}&amount=${t.suggestedAmount}&source=OPTIMIZED&optIndex=${i}" class="btn btn-sm btn-primary">Apply</a>` : ''}
                                    </div>
                                </div>
                            `).join('') : '<p class="text-xs text-subtle">Everyone is settled!</p>'}
                        </div>
                    </div>
                </div>
                <p class="text-xs text-subtle mt-4">${icons.get('sparkles').replace('<svg', '<svg style="width:14px;height:14px;display:inline;vertical-align:middle;margin-right:4px;"')} ${fmt.escapeHtml(opt.heuristicNote)}</p>
            `;
        } catch (err) {
            toast.error(err.message);
        }
    }

    document.querySelectorAll('#st-filter-tabs .tab-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('#st-filter-tabs .tab-btn').forEach((b) => b.classList.remove('is-active'));
            btn.classList.add('is-active');
            statusFilter = btn.dataset.status;
            loadAll();
        });
    });

    layout.onPeriodChange(loadAll);
    await loadAll();
})();
