-- ============================================================================
-- SplitSphere Additive Migration (v2.1)
-- Safe to run on an existing v2.0 `splitsphere` database.
-- Note: `household_members` already supports `status ENUM('ACTIVE','LEFT','REMOVED')`
--       and `left_at TIMESTAMP NULL`, so no destructive table changes are needed.
-- ============================================================================

USE splitsphere;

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
