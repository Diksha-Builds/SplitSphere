-- ============================================================================
-- SplitSphere Database Indexes (MySQL 8.0+)
-- Phase 0 — Performance & Direct Traceability Indexes
-- Run after 01_schema.sql
-- ============================================================================

USE splitsphere;

-- M1: Member roster & active invitation lookup
CREATE INDEX idx_hm_household_status
    ON household_members (household_id, status);

CREATE INDEX idx_inv_household_active
    ON household_invitations (household_id, is_active);

-- M2, M3, M7, M9: Monthly expense filtering & adjustment lookup
CREATE INDEX idx_expenses_household_date_deleted
    ON expenses (household_id, expense_date, is_deleted);

CREATE INDEX idx_expenses_ref
    ON expenses (reference_expense_id);

-- M4: Participant split lookups
CREATE INDEX idx_splits_user_expense
    ON expense_splits (user_id, expense_id);

-- M4 & M5: Settlement filtering & dynamic obligation queries
CREATE INDEX idx_settlements_household_status
    ON settlements (household_id, status);

CREATE INDEX idx_settlements_participants
    ON settlements (payer_id, payee_id, status);

-- M4, M5 & M9: Direct settlement-to-split traceability & edit/delete lock check
CREATE INDEX idx_alloc_settlement
    ON settlement_allocations (settlement_id, allocation_status);

CREATE INDEX idx_alloc_split_status
    ON settlement_allocations (split_id, allocation_status);

-- M6: Proof version history lookup
CREATE INDEX idx_proofs_settlement
    ON payment_proofs (settlement_id, version_no);

-- M8: Unread notification feed & badge counter
CREATE INDEX idx_notif_recipient_read_time
    ON notifications (recipient_id, is_read, created_at);

-- M9: Chronological household audit history
CREATE INDEX idx_activity_household_time
    ON activity_logs (household_id, created_at);
