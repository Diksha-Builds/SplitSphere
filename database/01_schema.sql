-- ============================================================================
-- SplitSphere Database Schema (MySQL 8.0+)
-- Phase 0 — Approved 13-Table Design (v2.0)
-- Note: No `balances` table is created (per M4 requirement).
--       All financial values use DECIMAL(10,2).
-- ============================================================================

CREATE DATABASE IF NOT EXISTS splitsphere
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE splitsphere;

-- 1. users (Authentication & Individual Accounts)
CREATE TABLE IF NOT EXISTS users (
    user_id        INT AUTO_INCREMENT PRIMARY KEY,
    full_name      VARCHAR(100) NOT NULL,
    email          VARCHAR(150) NOT NULL,
    phone          VARCHAR(20)  NULL,
    password_hash  VARCHAR(255) NOT NULL,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. households (M1 — Shared Residence Group)
CREATE TABLE IF NOT EXISTS households (
    household_id   INT AUTO_INCREMENT PRIMARY KEY,
    household_name VARCHAR(100) NOT NULL,
    address        VARCHAR(255) NULL,
    currency_code  CHAR(3)      NOT NULL DEFAULT 'INR',
    created_by     INT          NOT NULL,
    is_active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_households_created_by FOREIGN KEY (created_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. household_members (M1 — Enforces Max 1 Active Household Per User)
CREATE TABLE IF NOT EXISTS household_members (
    member_id      INT AUTO_INCREMENT PRIMARY KEY,
    household_id   INT                                NOT NULL,
    user_id        INT                                NOT NULL,
    role           ENUM('ADMIN','MEMBER')             NOT NULL DEFAULT 'MEMBER',
    status         ENUM('ACTIVE','LEFT','REMOVED')    NOT NULL DEFAULT 'ACTIVE',
    active_user_id INT GENERATED ALWAYS AS (
                       CASE WHEN status = 'ACTIVE' THEN user_id ELSE NULL END
                   ) STORED,
    joined_at      TIMESTAMP                          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    left_at        TIMESTAMP                          NULL,
    CONSTRAINT uq_hm_active_user UNIQUE (active_user_id),
    CONSTRAINT fk_hm_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_hm_user FOREIGN KEY (user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. household_invitations (M1 — Unique Shareable Invitation Codes)
CREATE TABLE IF NOT EXISTS household_invitations (
    invitation_id INT AUTO_INCREMENT PRIMARY KEY,
    household_id  INT         NOT NULL,
    invite_code   VARCHAR(20) NOT NULL,
    created_by    INT         NOT NULL,
    is_active     BOOLEAN     NOT NULL DEFAULT TRUE,
    max_uses      INT         NULL,
    used_count    INT         NOT NULL DEFAULT 0,
    expires_at    TIMESTAMP   NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_inv_code UNIQUE (invite_code),
    CONSTRAINT chk_inv_max_uses CHECK (max_uses IS NULL OR max_uses > 0),
    CONSTRAINT chk_inv_used_count CHECK (used_count >= 0),
    CONSTRAINT fk_inv_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_inv_created_by FOREIGN KEY (created_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. fairness_criteria (M3 — Usage & Participation Criteria)
CREATE TABLE IF NOT EXISTS fairness_criteria (
    criterion_id   INT AUTO_INCREMENT PRIMARY KEY,
    household_id   INT                                 NOT NULL,
    criterion_type ENUM('DAYS_STAYED','CUSTOM_USAGE')  NOT NULL,
    criterion_name VARCHAR(80)                         NOT NULL,
    unit_label     VARCHAR(30)                         NOT NULL,
    description    VARCHAR(255)                        NULL,
    created_by     INT                                 NOT NULL,
    is_active      BOOLEAN                             NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP                           NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_fc_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_fc_created_by FOREIGN KEY (created_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. expenses (M2, M3, M9 — Regular & Post-Verification Adjustment Records)
CREATE TABLE IF NOT EXISTS expenses (
    expense_id           INT AUTO_INCREMENT PRIMARY KEY,
    household_id         INT                                                                                    NOT NULL,
    created_by           INT                                                                                    NOT NULL,
    paid_by              INT                                                                                    NOT NULL,
    expense_type         ENUM('REGULAR','ADJUSTMENT')                                                           NOT NULL DEFAULT 'REGULAR',
    reference_expense_id INT                                                                                    NULL,
    description          VARCHAR(200)                                                                           NOT NULL,
    category             ENUM('GROCERIES','ELECTRICITY','INTERNET','RENT','GAS','WATER','CLEANING','MAINTENANCE','OTHER') NOT NULL,
    total_amount         DECIMAL(10,2)                                                                          NOT NULL,
    split_module         ENUM('M2_STANDARD','M3_FAIRNESS')                                                      NOT NULL,
    split_method         ENUM('EQUAL','EXACT','PERCENTAGE','SHARE','DAYS_STAYED','CUSTOM_USAGE')                NOT NULL,
    criterion_id         INT                                                                                    NULL,
    expense_date         DATE                                                                                   NOT NULL,
    notes                VARCHAR(500)                                                                           NULL,
    is_deleted           BOOLEAN                                                                                NOT NULL DEFAULT FALSE,
    deleted_at           TIMESTAMP                                                                              NULL,
    deleted_by           INT                                                                                    NULL,
    created_at           TIMESTAMP                                                                              NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP                                                                              NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_expenses_amount_nonzero CHECK (total_amount <> 0),
    CONSTRAINT fk_expenses_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_created_by FOREIGN KEY (created_by)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_paid_by FOREIGN KEY (paid_by)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_deleted_by FOREIGN KEY (deleted_by)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_criterion FOREIGN KEY (criterion_id)
        REFERENCES fairness_criteria (criterion_id) ON DELETE RESTRICT,
    CONSTRAINT fk_expenses_reference FOREIGN KEY (reference_expense_id)
        REFERENCES expenses (expense_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. expense_splits (M2, M3, M4 — Per-Participant Shares)
CREATE TABLE IF NOT EXISTS expense_splits (
    split_id        INT AUTO_INCREMENT PRIMARY KEY,
    expense_id      INT                              NOT NULL,
    user_id         INT                              NOT NULL,
    input_value     DECIMAL(10,4)                    NULL,
    share_amount    DECIMAL(10,2)                    NOT NULL,
    settlement_flag ENUM('SELF_PAID','UNSETTLED')    NOT NULL DEFAULT 'UNSETTLED',
    created_at      TIMESTAMP                        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_splits_expense_user UNIQUE (expense_id, user_id),
    CONSTRAINT fk_splits_expense FOREIGN KEY (expense_id)
        REFERENCES expenses (expense_id) ON DELETE RESTRICT,
    CONSTRAINT fk_splits_user FOREIGN KEY (user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. settlements (M4, M5, M6 — Independent Settlement Records)
CREATE TABLE IF NOT EXISTS settlements (
    settlement_id   INT AUTO_INCREMENT PRIMARY KEY,
    household_id    INT                                                                 NOT NULL,
    payer_id        INT                                                                 NOT NULL,
    payee_id        INT                                                                 NOT NULL,
    amount          DECIMAL(10,2)                                                       NOT NULL,
    payment_method  ENUM('UPI','BANK_TRANSFER','CASH','OTHER')                          NOT NULL DEFAULT 'UPI',
    transaction_ref VARCHAR(100)                                                        NULL,
    source_type     ENUM('MANUAL','OPTIMIZED_SUGGESTION')                               NOT NULL DEFAULT 'MANUAL',
    status          ENUM('AWAITING_PROOF','PENDING','VERIFIED','REJECTED','CANCELLED')  NOT NULL DEFAULT 'AWAITING_PROOF',
    payer_notes     VARCHAR(300)                                                        NULL,
    paid_date       DATE                                                                NOT NULL,
    reviewed_by     INT                                                                 NULL,
    review_note     VARCHAR(300)                                                        NULL,
    reviewed_at     TIMESTAMP                                                           NULL,
    created_at      TIMESTAMP                                                           NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP                                                           NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_settlements_amount CHECK (amount > 0),
    CONSTRAINT chk_settlements_distinct_users CHECK (payer_id <> payee_id),
    CONSTRAINT fk_settlements_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_settlements_payer FOREIGN KEY (payer_id)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_settlements_payee FOREIGN KEY (payee_id)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_settlements_reviewed_by FOREIGN KEY (reviewed_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. settlement_allocations (M4, M5, M9 — Direct Settlement-to-Split Traceability)
CREATE TABLE IF NOT EXISTS settlement_allocations (
    allocation_id     BIGINT AUTO_INCREMENT PRIMARY KEY,
    settlement_id     INT                                                                NOT NULL,
    split_id          INT                                                                NOT NULL,
    allocation_role   ENUM('DIRECT','DEBTOR_OFFSET','CREDITOR_OFFSET')                   NOT NULL DEFAULT 'DIRECT',
    allocated_amount  DECIMAL(10,2)                                                      NOT NULL,
    allocation_status ENUM('AWAITING_PROOF','PENDING','VERIFIED','REJECTED','CANCELLED') NOT NULL DEFAULT 'AWAITING_PROOF',
    created_at        TIMESTAMP                                                          NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP                                                          NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_alloc_settlement_split_role UNIQUE (settlement_id, split_id, allocation_role),
    CONSTRAINT chk_alloc_amount CHECK (allocated_amount > 0),
    CONSTRAINT fk_alloc_settlement FOREIGN KEY (settlement_id)
        REFERENCES settlements (settlement_id) ON DELETE RESTRICT,
    CONSTRAINT fk_alloc_split FOREIGN KEY (split_id)
        REFERENCES expense_splits (split_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. payment_proofs (M6 — Versioned Receipt Metadata)
CREATE TABLE IF NOT EXISTS payment_proofs (
    proof_id          INT AUTO_INCREMENT PRIMARY KEY,
    settlement_id     INT                                             NOT NULL,
    uploaded_by       INT                                             NOT NULL,
    version_no        INT                                             NOT NULL DEFAULT 1,
    original_filename VARCHAR(255)                                    NOT NULL,
    stored_filename   VARCHAR(255)                                    NOT NULL,
    relative_path     VARCHAR(500)                                    NOT NULL,
    mime_type         ENUM('image/jpeg','image/png','application/pdf') NOT NULL,
    file_size_bytes   BIGINT                                          NOT NULL,
    review_status     ENUM('PENDING','VERIFIED','REJECTED')           NOT NULL DEFAULT 'PENDING',
    reviewed_by       INT                                             NULL,
    review_note       VARCHAR(300)                                    NULL,
    reviewed_at       TIMESTAMP                                       NULL,
    uploaded_at       TIMESTAMP                                       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_proofs_stored_filename UNIQUE (stored_filename),
    CONSTRAINT uq_proofs_settlement_version UNIQUE (settlement_id, version_no),
    CONSTRAINT chk_proofs_version CHECK (version_no >= 1),
    CONSTRAINT chk_proofs_file_size CHECK (file_size_bytes > 0 AND file_size_bytes <= 5242880),
    CONSTRAINT fk_proofs_settlement FOREIGN KEY (settlement_id)
        REFERENCES settlements (settlement_id) ON DELETE RESTRICT,
    CONSTRAINT fk_proofs_uploaded_by FOREIGN KEY (uploaded_by)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_proofs_reviewed_by FOREIGN KEY (reviewed_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. monthly_budgets (M7, M8 — Shared Monthly Budget + Crossing-Event Guard)
CREATE TABLE IF NOT EXISTS monthly_budgets (
    budget_id                INT AUTO_INCREMENT PRIMARY KEY,
    household_id             INT           NOT NULL,
    budget_year              SMALLINT      NOT NULL,
    budget_month             TINYINT       NOT NULL,
    budget_amount            DECIMAL(10,2) NOT NULL,
    exceeded_event_active    BOOLEAN       NOT NULL DEFAULT FALSE,
    last_exceeded_notified_at TIMESTAMP    NULL,
    updated_by               INT           NOT NULL,
    created_at               TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_budget_household_period UNIQUE (household_id, budget_year, budget_month),
    CONSTRAINT chk_budget_year CHECK (budget_year >= 2024),
    CONSTRAINT chk_budget_month CHECK (budget_month BETWEEN 1 AND 12),
    CONSTRAINT chk_budget_amount CHECK (budget_amount > 0),
    CONSTRAINT fk_budgets_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_budgets_updated_by FOREIGN KEY (updated_by)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 12. notifications (M8 — In-App Notifications Only)
CREATE TABLE IF NOT EXISTS notifications (
    notification_id   INT AUTO_INCREMENT PRIMARY KEY,
    household_id      INT          NOT NULL,
    recipient_id      INT          NOT NULL,
    notification_type ENUM(
                          'EXPENSE_ADDED',
                          'BUDGET_EXCEEDED',
                          'SETTLEMENT_PENDING',
                          'SETTLEMENT_VERIFIED',
                          'SETTLEMENT_REJECTED',
                          'ADMIN_TRANSFERRED'
                      )            NOT NULL,
    title             VARCHAR(150) NOT NULL,
    message           TEXT         NOT NULL,
    expense_id        INT          NULL,
    budget_id         INT          NULL,
    settlement_id     INT          NULL,
    is_read           BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at           TIMESTAMP    NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_recipient FOREIGN KEY (recipient_id)
        REFERENCES users (user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_expense FOREIGN KEY (expense_id)
        REFERENCES expenses (expense_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_budget FOREIGN KEY (budget_id)
        REFERENCES monthly_budgets (budget_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notif_settlement FOREIGN KEY (settlement_id)
        REFERENCES settlements (settlement_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 13. activity_logs (M9 — Immutable Audit History)
CREATE TABLE IF NOT EXISTS activity_logs (
    log_id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    household_id    INT          NOT NULL,
    actor_id        INT          NOT NULL,
    entity_type     ENUM(
                        'HOUSEHOLD',
                        'MEMBER',
                        'INVITATION',
                        'EXPENSE',
                        'ADJUSTMENT',
                        'SETTLEMENT',
                        'ALLOCATION',
                        'PAYMENT_PROOF',
                        'BUDGET'
                    )            NOT NULL,
    entity_id       INT          NOT NULL,
    action_type     VARCHAR(40)  NOT NULL,
    summary         VARCHAR(500) NOT NULL,
    old_values_json JSON         NULL,
    new_values_json JSON         NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_activity_household FOREIGN KEY (household_id)
        REFERENCES households (household_id) ON DELETE RESTRICT,
    CONSTRAINT fk_activity_actor FOREIGN KEY (actor_id)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 14. user_preferences (Persisted Notification Preferences per User)
CREATE TABLE IF NOT EXISTS user_preferences (
    user_id              INT       PRIMARY KEY,
    expense_updates      BOOLEAN   NOT NULL DEFAULT TRUE,
    settlement_reminders BOOLEAN   NOT NULL DEFAULT TRUE,
    budget_alerts        BOOLEAN   NOT NULL DEFAULT TRUE,
    updated_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_prefs_user FOREIGN KEY (user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
