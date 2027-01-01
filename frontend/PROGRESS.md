# SplitSphere Frontend Progress

- [x] Inspection of existing files, Figma PDF (10 pages), and `docs/api-contract.md`
- [x] Section A: Shared layout, theme CSS, utils, stateful mock API, API dispatcher, modal/toast/layout components, entry router
- [x] Section B: Register, Login, Onboarding (Create / Join household)
- [x] Section C: Dashboard, Add/Edit Expense modal (M2 + M3 fairness), Expense Detail & Adjustments modal
- [x] Section D: Settlements (Obligations, Settlements workflow, Proofs, Verify/Reject/Cancel, M5 Optimization) & Settle Up
- [x] Section E: Household (Members, Invites, Revoke, Admin transfer, Remove, Leave, Fairness criteria), Budget (Analytics, SVG donut & 6-month trend, Admin edit), History (Transactions + Audit Trail filters), Notifications & Profile (Preferences mock-only)
- [x] Final verification: script tags, links, imports, syntax checks, calculation checks
  - HTML href/src links: 0 broken
  - `api.*` calls vs `api.js` & `mock-api.js`: 48 checked, 0 missing
  - Seed math (Dec 2026): ₹34,000 total, ₹8,500 equal share, zero-sum balances (Aarav +₹16,500, Priya -₹2,500, Rohan -₹6,100, Sneha -₹7,900)
  - Note: `node` is not installed in this environment, so `node --check` could not be executed.
