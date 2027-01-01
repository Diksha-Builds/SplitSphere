/* ============================================================================
 * SplitSphere — Household Page Controller
 * ============================================================================ */

(async function () {
    const api = window.SplitSphereApi;
    const fmt = window.SplitSphereFormat;
    const icons = window.SplitSphereIcons;
    const storage = window.SplitSphereStorage;
    const layout = window.SplitSphereLayout;
    const modal = window.SplitSphereModal;
    const toast = window.SplitSphereToast;

    document.getElementById('invite-card-icon').innerHTML = icons.get('mail');
    document.getElementById('hh-invite-top-btn').innerHTML = `${icons.get('plus')} <span>Invite flatmate</span>`;
    document.getElementById('hh-edit-btn').innerHTML = `${icons.get('edit')} <span>Edit household</span>`;
    document.getElementById('add-criterion-btn').innerHTML = `${icons.get('plus')} <span>Add criterion</span>`;
    document.getElementById('hh-add-email-btn').innerHTML = `${icons.get('users')} <span>Add member by email</span>`;

    const ctx = await layout.init({ activePage: 'household', breadcrumb: 'Household', showMonthSwitcher: true });
    if (!ctx) return;

    const { session } = ctx;
    let household = ctx.household;
    let members = [];

    function openInviteModal() {
        if (household.myRole !== 'ADMIN') {
            toast.warning('Only the household Admin can generate invite codes.');
            return;
        }
        const handle = modal.open({
            title: 'Invite a flatmate',
            subtitle: `Generate a shareable invite code for ${household.householdName}.`,
            size: 'sm',
            bodyHtml: `
                <div class="form-grid">
                    <div class="form-group">
                        <label class="form-label" for="inv-uses">Max uses</label>
                        <input class="form-control" id="inv-uses" type="number" min="1" max="50" value="5">
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="inv-days">Expires in (days)</label>
                        <input class="form-control" id="inv-days" type="number" min="1" max="90" value="7">
                    </div>
                </div>
                <div id="inv-result" class="mt-4"></div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="inv-close">Close</button>
                <button type="button" class="btn btn-primary" id="inv-generate">Generate code</button>
            `
        });

        handle.el.querySelector('#inv-close').addEventListener('click', () => handle.close());
        handle.el.querySelector('#inv-generate').addEventListener('click', async () => {
            try {
                const res = await api.createInvitation(household.householdId, {
                    maxUses: Number(handle.el.querySelector('#inv-uses').value || 5),
                    expiresInDays: Number(handle.el.querySelector('#inv-days').value || 7)
                });
                const inv = res.data;
                handle.el.querySelector('#inv-result').innerHTML = `
                    <div class="card-soft flex items-center justify-between gap-2">
                        <div>
                            <div class="text-xs text-subtle">Invite code</div>
                            <div class="font-mono font-bold text-lg">${fmt.escapeHtml(inv.inviteCode)}</div>
                        </div>
                        <button type="button" class="btn btn-sm btn-secondary" id="copy-gen-code">${icons.get('copy')} Copy</button>
                    </div>
                `;
                handle.el.querySelector('#copy-gen-code').addEventListener('click', async () => {
                    try { await navigator.clipboard.writeText(inv.inviteCode); toast.success('Code copied!'); }
                    catch (_e) { toast.info(`Code: ${inv.inviteCode}`); }
                });
                toast.success('Invite code generated!');
                await loadAll();
            } catch (err) {
                toast.error(err.message);
            }
        });
    }

    function openAddByEmailModal() {
        const handle = modal.open({
            title: 'Add member by email',
            subtitle: 'Adds an already registered SplitSphere user directly.',
            size: 'sm',
            bodyHtml: `
                <div class="form-group">
                    <label class="form-label" for="add-mem-email">Registered email address</label>
                    <input class="form-control" id="add-mem-email" type="email" placeholder="flatmate@example.com">
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="am-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="am-submit">Add member</button>
            `
        });
        handle.el.querySelector('#am-cancel').addEventListener('click', () => handle.close());
        handle.el.querySelector('#am-submit').addEventListener('click', async () => {
            const email = handle.el.querySelector('#add-mem-email').value.trim();
            if (!email) { toast.warning('Enter an email address.'); return; }
            try {
                await api.addMember(household.householdId, { email });
                toast.success('Member added!');
                handle.close();
                await loadAll();
            } catch (err) {
                toast.error(err.message);
            }
        });
    }

    function openEditHouseholdModal() {
        const handle = modal.open({
            title: 'Edit household',
            size: 'sm',
            bodyHtml: `
                <div class="flex flex-col gap-3">
                    <div class="form-group">
                        <label class="form-label" for="edit-hh-name">Household name</label>
                        <input class="form-control" id="edit-hh-name" type="text" value="${fmt.escapeHtml(household.householdName)}">
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="edit-hh-addr">Address <span class="optional">(optional)</span></label>
                        <input class="form-control" id="edit-hh-addr" type="text" value="${fmt.escapeHtml(household.address || '')}">
                    </div>
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="eh-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="eh-save">Save changes</button>
            `
        });
        handle.el.querySelector('#eh-cancel').addEventListener('click', () => handle.close());
        handle.el.querySelector('#eh-save').addEventListener('click', async () => {
            try {
                const res = await api.updateHousehold(household.householdId, {
                    householdName: handle.el.querySelector('#edit-hh-name').value.trim(),
                    address: handle.el.querySelector('#edit-hh-addr').value.trim()
                });
                household = res.data;
                layout.updateHouseholdInfo(household);
                toast.success('Household updated.');
                handle.close();
                await loadAll();
            } catch (err) {
                toast.error(err.message);
            }
        });
    }

    function openAddCriterionModal() {
        const handle = modal.open({
            title: 'Add fair usage criterion',
            size: 'sm',
            bodyHtml: `
                <div class="flex flex-col gap-3">
                    <div class="form-group">
                        <label class="form-label" for="cr-type">Type</label>
                        <select class="form-control" id="cr-type">
                            <option value="DAYS_STAYED">Days Stayed</option>
                            <option value="CUSTOM_USAGE">Custom Usage</option>
                        </select>
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="cr-name">Name</label>
                        <input class="form-control" id="cr-name" type="text" placeholder="e.g. Guest nights or EV charging">
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="cr-unit">Unit label</label>
                        <input class="form-control" id="cr-unit" type="text" placeholder="e.g. nights, kWh, units">
                    </div>
                    <div class="form-group">
                        <label class="form-label" for="cr-desc">Description <span class="optional">(optional)</span></label>
                        <input class="form-control" id="cr-desc" type="text" placeholder="How should this be measured?">
                    </div>
                </div>
            `,
            footerHtml: `
                <button type="button" class="btn btn-secondary" id="cr-cancel">Cancel</button>
                <button type="button" class="btn btn-primary" id="cr-save">Save criterion</button>
            `
        });
        handle.el.querySelector('#cr-cancel').addEventListener('click', () => handle.close());
        handle.el.querySelector('#cr-save').addEventListener('click', async () => {
            try {
                await api.createFairnessCriterion(household.householdId, {
                    criterionType: handle.el.querySelector('#cr-type').value,
                    criterionName: handle.el.querySelector('#cr-name').value.trim(),
                    unitLabel: handle.el.querySelector('#cr-unit').value.trim(),
                    description: handle.el.querySelector('#cr-desc').value.trim()
                });
                toast.success('Fair usage criterion created.');
                handle.close();
                await loadAll();
            } catch (err) {
                toast.error(err.message);
            }
        });
    }

    async function loadAll() {
        const period = storage.getPeriod();
        try {
            const [hhRes, memRes, expRes, crRes] = await Promise.all([
                api.getHousehold(household.householdId),
                api.listMembers(household.householdId),
                api.listExpenses(household.householdId, { year: period.year, month: period.month }),
                api.listFairnessCriteria(household.householdId)
            ]);
            household = hhRes.data;
            const allMembers = memRes.data || [];
            members = allMembers.filter((m) => m.status === 'ACTIVE');
            const pastMembers = allMembers.filter((m) => m.status !== 'ACTIVE');
            const expenses = expRes.data || [];
            const criteria = crRes.data || [];
            const isAdmin = household.myRole === 'ADMIN';

            layout.updateHouseholdInfo(household);
            document.getElementById('hh-subtitle').textContent = `Manage your ${household.householdName} flatmates and see what everyone contributed.`;
            document.getElementById('hh-invite-side-btn').innerHTML = `${icons.get('plus')} <span>Invite to ${fmt.escapeHtml(household.householdName)}</span>`;
            document.getElementById('hh-edit-btn').classList.toggle('hidden', !isAdmin);
            document.getElementById('hh-add-email-btn').classList.toggle('hidden', !isAdmin);
            document.getElementById('hh-invite-top-btn').classList.toggle('hidden', !isAdmin);
            document.getElementById('hh-invite-side-btn').classList.toggle('hidden', !isAdmin);
            document.getElementById('hh-invitations-card').classList.toggle('hidden', !isAdmin);
            const leaveBtn = document.getElementById('hh-leave-btn');
            const memNote = document.getElementById('hh-membership-note');
            if (leaveBtn) leaveBtn.classList.toggle('hidden', !isAdmin);
            if (memNote) {
                memNote.textContent = isAdmin
                    ? 'As Admin, you can remove eligible members once their dues are cleared. To archive and leave, all other members must be removed or you must transfer the Admin role first.'
                    : 'Only the household Admin can remove members once all dues are cleared. Contact your Admin when you move out.';
            }
            if (!isAdmin) {
                document.getElementById('invite-card-copy').textContent = `Ask your household Admin to generate an invite code or add a new flatmate to ${household.householdName}.`;
            }

            // Banner
            document.getElementById('hh-banner').innerHTML = `
                <div class="flex items-center gap-4">
                    <span class="icon-tile icon-tile-white" style="width:46px;height:46px;">${icons.get('home')}</span>
                    <div>
                        <h2 style="font-size:1.35rem;">${fmt.escapeHtml(household.householdName)}</h2>
                        <div class="text-xs text-muted mt-1">
                            ${members.length} ${members.length === 1 ? 'flatmate' : 'flatmates'} · Equal split${household.address ? ` · ${fmt.escapeHtml(household.address)}` : ''}
                        </div>
                    </div>
                </div>
                <div class="avatar-stack">
                    ${members.slice(0, 6).map((m) => fmt.avatarHtml(m.userId, m.fullName)).join('')}
                </div>
            `;

            // Monthly paid per member (computed from expenses)
            const paidPaise = new Map();
            expenses.forEach((e) => {
                paidPaise.set(e.paidBy, (paidPaise.get(e.paidBy) || 0) + fmt.toPaise(e.totalAmount));
            });

            document.getElementById('hh-members-subtitle').textContent = `Active members, settlement status, and ${fmt.monthName(period.month)} contributions`;
            document.getElementById('hh-members-list').innerHTML = `
                <div class="stack-list">
                    ${members.map((m) => {
                        const isMe = m.userId === session.userId;
                        const paid = fmt.fromPaise(paidPaise.get(m.userId) || 0);
                        const roleSub = `${m.role === 'ADMIN' ? 'Admin' : 'Member'}${isMe ? ' · you' : ''}`;
                        const owes = Number(m.userOwes || 0);
                        const owed = Number(m.owedToUser || 0);
                        const pendingCnt = Number(m.pendingSettlementCount || 0);
                        const settled = m.isSettled !== undefined ? Boolean(m.isSettled) : (owes === 0 && owed === 0 && pendingCnt === 0);

                        let statusBadgeHtml = '';
                        if (settled) {
                            statusBadgeHtml = '<span class="badge badge-success">Cleared</span>';
                        } else {
                            const parts = [];
                            if (owes > 0) parts.push(`<span class="badge badge-danger">Owes ${fmt.currency(owes)}</span>`);
                            if (owed > 0) parts.push(`<span class="badge badge-warning">Owed ${fmt.currency(owed)}</span>`);
                            if (pendingCnt > 0) parts.push(`<span class="badge badge-warning">${pendingCnt} pending</span>`);
                            statusBadgeHtml = parts.join(' ');
                        }

                        const adminActions = isAdmin && !isMe ? `
                            <div class="flex gap-2 mt-2 justify-end flex-wrap">
                                <button type="button" class="btn btn-sm btn-soft" data-transfer-id="${m.userId}" data-name="${fmt.escapeHtml(m.fullName)}">Make Admin</button>
                                <button type="button" class="btn btn-sm btn-danger" data-remove-id="${m.userId}" data-name="${fmt.escapeHtml(m.fullName)}" data-settled="${settled}" data-owes="${owes}" data-owed="${owed}" data-pending="${pendingCnt}">Remove member</button>
                            </div>
                        ` : '';
                        return `
                            <div class="stack-item" style="align-items:flex-start;flex-wrap:wrap;">
                                <div class="flex items-center gap-3 min-w-0">
                                    ${fmt.avatarHtml(m.userId, m.fullName, 'avatar-lg')}
                                    <div>
                                        <div class="flex items-center gap-2 flex-wrap">
                                            <span class="font-bold">${fmt.escapeHtml(m.fullName)}</span>
                                            ${m.role === 'ADMIN' ? '<span class="badge badge-lavender">Admin</span>' : ''}
                                            ${statusBadgeHtml}
                                        </div>
                                        <div class="text-xs text-subtle">${fmt.escapeHtml(roleSub)} · ${fmt.escapeHtml(m.email)}</div>
                                    </div>
                                </div>
                                <div class="text-right">
                                    <div class="font-bold tabular-nums">${fmt.currency(paid)}</div>
                                    <div class="text-xs text-subtle">Paid in ${fmt.monthName(period.month)}</div>
                                    ${adminActions}
                                </div>
                            </div>
                        `;
                    }).join('')}
                </div>
            `;

            const pastCard = document.getElementById('hh-past-members-card');
            const pastListEl = document.getElementById('hh-past-members-list');
            if (pastCard && pastListEl) {
                pastCard.classList.toggle('hidden', pastMembers.length === 0);
                if (pastMembers.length) {
                    pastListEl.innerHTML = `<div class="stack-list">${pastMembers.map((pm) => `
                        <div class="stack-item">
                            <div class="flex items-center gap-3">
                                ${fmt.avatarHtml(pm.userId, pm.fullName, 'avatar-sm')}
                                <div>
                                    <div class="font-semibold text-sm">${fmt.escapeHtml(pm.fullName)}</div>
                                    <div class="text-xs text-subtle">${fmt.escapeHtml(pm.email)} · ${pm.leftAt ? `Ended ${fmt.fullDate(pm.leftAt)}` : 'Former member'}</div>
                                </div>
                            </div>
                            <span class="badge badge-neutral">${fmt.escapeHtml(pm.status)}</span>
                        </div>
                    `).join('')}</div>`;
                }
            }

            document.querySelectorAll('[data-transfer-id]').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const targetId = Number(btn.dataset.transferId);
                    const okC = await modal.confirm({
                        title: 'Transfer Admin role?',
                        message: `${btn.dataset.name} will become the household Admin and you will become a Member.`,
                        confirmText: 'Transfer Admin'
                    });
                    if (!okC) return;
                    try {
                        await api.transferAdmin(household.householdId, { newAdminUserId: targetId });
                        toast.success(`Admin role transferred to ${fmt.firstName(btn.dataset.name)}.`);
                        await loadAll();
                    } catch (err) {
                        toast.error(err.message);
                    }
                });
            });

            document.querySelectorAll('[data-remove-id]').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const targetId = Number(btn.dataset.removeId);
                    const targetName = btn.dataset.name;
                    const settled = btn.dataset.settled === 'true';
                    const owes = Number(btn.dataset.owes || 0);
                    const owed = Number(btn.dataset.owed || 0);
                    const pendingCnt = Number(btn.dataset.pending || 0);

                    if (!settled) {
                        const details = [];
                        if (owes > 0) details.push(`still owes ${fmt.currency(owes)}`);
                        if (owed > 0) details.push(`is owed ${fmt.currency(owed)}`);
                        if (pendingCnt > 0) details.push(`has ${pendingCnt} pending settlement(s)`);
                        toast.warning(`Cannot remove ${fmt.firstName(targetName)} yet: ${details.join(' and ')}. Clear all dues first.`);
                        return;
                    }

                    const okC = await modal.confirm({
                        title: `Remove ${fmt.firstName(targetName)} from active household?`,
                        message: `${targetName}'s dues are cleared. They will lose access to future expenses and active household operations, while keeping read-only access to historical records from their membership period.`,
                        confirmText: 'Remove member',
                        danger: true
                    });
                    if (!okC) return;
                    try {
                        await api.removeMember(household.householdId, targetId);
                        toast.success(`${fmt.firstName(targetName)} has been removed. Historical records remain preserved.`);
                        await loadAll();
                    } catch (err) {
                        toast.error(fmt.formatErrorSummary(err));
                    }
                });
            });

            // Fairness criteria
            const crEl = document.getElementById('hh-criteria-list');
            if (!criteria.length) {
                crEl.innerHTML = '<p class="text-sm text-muted">No fair usage criteria added yet.</p>';
            } else {
                crEl.innerHTML = `<div class="stack-list">${criteria.map((cr) => `
                    <div class="stack-item">
                        <div>
                            <div class="font-semibold text-sm">${fmt.escapeHtml(cr.criterionName)} <span class="badge badge-lavender" style="font-size:10px;">${fmt.escapeHtml(cr.unitLabel)}</span></div>
                            <div class="text-xs text-subtle mt-1">${fmt.escapeHtml(cr.description || fmt.splitMethodLabel(cr.criterionType))}</div>
                        </div>
                        <span class="badge badge-neutral">${fmt.escapeHtml(fmt.splitMethodLabel(cr.criterionType))}</span>
                    </div>
                `).join('')}</div>`;
            }

            // Admin Invitations
            if (isAdmin) {
                const invRes = await api.listInvitations(household.householdId);
                const invs = invRes.data || [];
                const invEl = document.getElementById('hh-invitations-list');
                if (!invs.length) {
                    invEl.innerHTML = '<p class="text-sm text-muted">No invitations created yet.</p>';
                } else {
                    invEl.innerHTML = `<div class="stack-list">${invs.map((i) => {
                        const expired = i.expiresAt && new Date(i.expiresAt).getTime() < Date.now();
                        const statusBadge = !i.isActive
                            ? '<span class="badge badge-neutral">Revoked</span>'
                            : expired
                                ? '<span class="badge badge-danger">Expired</span>'
                                : '<span class="badge badge-success">Active</span>';
                        return `
                            <div class="stack-item flex-wrap">
                                <div>
                                    <div class="flex items-center gap-2">
                                        <span class="font-mono font-bold">${fmt.escapeHtml(i.inviteCode)}</span>
                                        ${statusBadge}
                                    </div>
                                    <div class="text-xs text-subtle mt-1">Used ${i.usedCount}/${i.maxUses || '∞'} · Expires ${fmt.fullDate(i.expiresAt)}</div>
                                </div>
                                <div class="flex gap-2">
                                    ${i.isActive && !expired ? `<button type="button" class="btn btn-sm btn-secondary" data-copy-code="${fmt.escapeHtml(i.inviteCode)}">${icons.get('copy')} Copy</button>` : ''}
                                    ${i.isActive ? `<button type="button" class="btn btn-sm btn-danger" data-revoke-id="${i.invitationId}">Revoke</button>` : ''}
                                </div>
                            </div>
                        `;
                    }).join('')}</div>`;

                    invEl.querySelectorAll('[data-copy-code]').forEach((b) => {
                        b.addEventListener('click', async () => {
                            try { await navigator.clipboard.writeText(b.dataset.copyCode); toast.success('Invite code copied!'); }
                            catch (_e) { toast.info(`Code: ${b.dataset.copyCode}`); }
                        });
                    });
                    invEl.querySelectorAll('[data-revoke-id]').forEach((b) => {
                        b.addEventListener('click', async () => {
                            const okC = await modal.confirm({ title: 'Revoke invite code?', message: 'No one else will be able to join with this code.', confirmText: 'Revoke', danger: true });
                            if (!okC) return;
                            try {
                                await api.revokeInvitation(household.householdId, Number(b.dataset.revokeId));
                                toast.success('Invitation revoked.');
                                await loadAll();
                            } catch (err) {
                                toast.error(err.message);
                            }
                        });
                    });
                }
            }
        } catch (err) {
            toast.error(err.message);
        }
    }

    document.getElementById('hh-invite-top-btn').addEventListener('click', openInviteModal);
    document.getElementById('hh-invite-side-btn').addEventListener('click', openInviteModal);
    document.getElementById('hh-add-email-btn').addEventListener('click', openAddByEmailModal);
    document.getElementById('hh-edit-btn').addEventListener('click', openEditHouseholdModal);
    document.getElementById('add-criterion-btn').addEventListener('click', openAddCriterionModal);

    document.getElementById('hh-leave-btn').addEventListener('click', async () => {
        const okC = await modal.confirm({
            title: 'Leave household?',
            message: `You will lose access to ${household.householdName}'s active expenses. All dues must be settled first.`,
            confirmText: 'Leave household',
            danger: true
        });
        if (!okC) return;
        try {
            await api.leaveHousehold(household.householdId);
            toast.success('You left the household.');
            window.location.href = 'onboarding.html';
        } catch (err) {
            toast.error(err.message);
        }
    });

    layout.onPeriodChange(loadAll);
    await loadAll();
})();
