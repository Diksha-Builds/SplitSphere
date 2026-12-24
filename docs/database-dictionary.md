# SplitSphere — Database Dictionary (MySQL 8)

> **Database Name:** `splitsphere`  
> **Engine / Charset:** InnoDB • `utf8mb4` / `utf8mb4_unicode_ci`  
> **Total Tables:** 13  
> **Monetary Type:** `DECIMAL(10,2)` everywhere (never `FLOAT`/`DOUBLE`)  
> **No `balances` Table:** Honors M4's approved requirement (*no separate balance-calculation module*)  
> **ER Diagrams:** Maintained separately by the team (not duplicated in this file).

---

## Table Summary

| # | Table Name | Module | Purpose |
| :--- | :--- | :--- | :--- |
| 1 | `users` | Auth | Registered flatmate accounts |
| 2 | `households` | M1 | Shared residence household groups |
| 3 | `household_members` | M1 | Membership history + DB-level single active household guard |
| 4 | `household_invitations` | M1 | Shareable unique invitation codes |
| 5 | `fairness_criteria` | M3 | Usage/participation criterion definitions |
| 6 | `expenses` | M2, M3, M9 | Regular shared expenses and linked post-verification adjustments |
| 7 | `expense_splits` | M2, M3, M4 | Per-participant calculated INR shares & input metadata |
| 8 | `settlements` | M4, M5, M6 | Independent settlement payment records and review lifecycle |
| 9 | `settlement_allocations` | M4, M5, M9 | M:N bridge linking settlements to specific `expense_splits` |
| 10 | `payment_proofs` | M6 | Uploaded receipt metadata and versioned review history |
| 11 | `monthly_budgets` | M7, M8 | Shared monthly budget limit + crossing-event alert guard |
| 12 | `notifications` | M8 | In-app notifications only |
| 13 | `activity_logs` | M9 | Immutable audit history with optional JSON snapshots |

---

## Detailed Column Specifications

### 1. `users`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `user_id` | `INT` | PK, AUTO_INCREMENT | Unique user identifier |
| `full_name` | `VARCHAR(100)` | NOT NULL | Flatmate full name |
| `email` | `VARCHAR(150)` | NOT NULL, UNIQUE | Lowercase login email |
| `phone` | `VARCHAR(20)` | NULL | Optional contact number |
| `password_hash` | `VARCHAR(255)` | NOT NULL | `jBCrypt` salted hash |
| `is_active` | `BOOLEAN` | NOT NULL, DEFAULT `TRUE` | Account active flag |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Registration timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Last update timestamp |

### 2. `households`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `household_id` | `INT` | PK, AUTO_INCREMENT | Unique household ID |
| `household_name` | `VARCHAR(100)` | NOT NULL | Residence name |
| `address` | `VARCHAR(255)` | NULL | Optional residence address |
| `currency_code` | `CHAR(3)` | NOT NULL, DEFAULT `'INR'` | Default `INR` (`₹`) |
| `created_by` | `INT` | FK → `users(user_id)`, NOT NULL | Original creator |
| `is_active` | `BOOLEAN` | NOT NULL, DEFAULT `TRUE` | Archived (`FALSE`) only when sole member leaves |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Creation timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Last update timestamp |

### 3. `household_members`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `member_id` | `INT` | PK, AUTO_INCREMENT | Membership record ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `user_id` | `INT` | FK → `users(user_id)`, NOT NULL | User ID |
| `role` | `ENUM('ADMIN','MEMBER')` | NOT NULL, DEFAULT `'MEMBER'` | Role inside household |
| `status` | `ENUM('ACTIVE','LEFT','REMOVED')` | NOT NULL, DEFAULT `'ACTIVE'` | Membership state |
| `active_user_id` | `INT` | GENERATED STORED, UNIQUE | Equals `user_id` when `ACTIVE`, else `NULL` (enforces 1 active household per user) |
| `joined_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Join timestamp (preserved across `ADMIN` transfer) |
| `left_at` | `TIMESTAMP` | NULL | Populated when `LEFT` or `REMOVED` |

### 4. `household_invitations`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `invitation_id` | `INT` | PK, AUTO_INCREMENT | Invitation ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Target household |
| `invite_code` | `VARCHAR(20)` | NOT NULL, UNIQUE | 8-char uppercase alphanumeric code |
| `created_by` | `INT` | FK → `users(user_id)`, NOT NULL | Issuing `ADMIN` |
| `is_active` | `BOOLEAN` | NOT NULL, DEFAULT `TRUE` | Revocable by `ADMIN` |
| `max_uses` | `INT` | NULL, CHECK (`IS NULL OR > 0`) | Optional join cap |
| `used_count` | `INT` | NOT NULL, DEFAULT `0`, CHECK (`>= 0`) | Join count |
| `expires_at` | `TIMESTAMP` | NULL | Default 7 days from creation |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |

### 5. `fairness_criteria`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `criterion_id` | `INT` | PK, AUTO_INCREMENT | Criterion ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `criterion_type` | `ENUM('DAYS_STAYED','CUSTOM_USAGE')` | NOT NULL | Fairness type |
| `criterion_name` | `VARCHAR(80)` | NOT NULL | e.g., `Days Stayed`, `Electricity Sub-meter` |
| `unit_label` | `VARCHAR(30)` | NOT NULL | e.g., `days`, `kWh`, `weight` |
| `description` | `VARCHAR(255)` | NULL | Optional rule explanation |
| `created_by` | `INT` | FK → `users(user_id)`, NOT NULL | Creator |
| `is_active` | `BOOLEAN` | NOT NULL, DEFAULT `TRUE` | Soft toggle |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |

### 6. `expenses`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `expense_id` | `INT` | PK, AUTO_INCREMENT | Expense ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `created_by` | `INT` | FK → `users(user_id)`, NOT NULL | Owner (governs edit/soft-delete/adjustment) |
| `paid_by` | `INT` | FK → `users(user_id)`, NOT NULL | Flatmate who paid bill |
| `expense_type` | `ENUM('REGULAR','ADJUSTMENT')` | NOT NULL, DEFAULT `'REGULAR'` | Distinguishes post-verification adjustments |
| `reference_expense_id` | `INT` | FK → `expenses(expense_id)`, NULL | Original expense linked to an `ADJUSTMENT` |
| `description` | `VARCHAR(200)` | NOT NULL | Expense title/description |
| `category` | `ENUM('GROCERIES','ELECTRICITY','INTERNET','RENT','GAS','WATER','CLEANING','MAINTENANCE','OTHER')` | NOT NULL | 9 default categories |
| `total_amount` | `DECIMAL(10,2)` | NOT NULL, CHECK (`<> 0`) | Positive for `REGULAR`; signed non-zero for `ADJUSTMENT` |
| `split_module` | `ENUM('M2_STANDARD','M3_FAIRNESS')` | NOT NULL | Module origin |
| `split_method` | `ENUM('EQUAL','EXACT','PERCENTAGE','SHARE','DAYS_STAYED','CUSTOM_USAGE')` | NOT NULL | Method used |
| `criterion_id` | `INT` | FK → `fairness_criteria(criterion_id)`, NULL | Required for M3 fairness splits |
| `expense_date` | `DATE` | NOT NULL | Drives budget month (matches original month for adjustments) |
| `notes` | `VARCHAR(500)` | NULL | Optional remark / adjustment reason |
| `is_deleted` | `BOOLEAN` | NOT NULL, DEFAULT `FALSE` | Soft-delete flag |
| `deleted_at` | `TIMESTAMP` | NULL | Soft-deletion time |
| `deleted_by` | `INT` | FK → `users(user_id)`, NULL | Deleting user |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Updated timestamp |

### 7. `expense_splits`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `split_id` | `INT` | PK, AUTO_INCREMENT | Split row ID |
| `expense_id` | `INT` | FK → `expenses(expense_id)`, NOT NULL | Parent expense |
| `user_id` | `INT` | FK → `users(user_id)`, NOT NULL | Participating flatmate |
| `input_value` | `DECIMAL(10,4)` | NULL | `%`, share ratio, days stayed, or custom value |
| `share_amount` | `DECIMAL(10,2)` | NOT NULL | Calculated INR share |
| `settlement_flag` | `ENUM('SELF_PAID','UNSETTLED')` | NOT NULL, DEFAULT `'UNSETTLED'` | `SELF_PAID` when `user_id = paid_by` |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Timestamp |
| *Table Constraint* | | UNIQUE (`expense_id`, `user_id`) | One split per participant per expense |

### 8. `settlements`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `settlement_id` | `INT` | PK, AUTO_INCREMENT | Settlement ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `payer_id` | `INT` | FK → `users(user_id)`, NOT NULL | Paying flatmate |
| `payee_id` | `INT` | FK → `users(user_id)`, NOT NULL | Receiving flatmate (sole verifier) |
| `amount` | `DECIMAL(10,2)` | NOT NULL, CHECK (`> 0`) | Total payment amount (INR) |
| `payment_method` | `ENUM('UPI','BANK_TRANSFER','CASH','OTHER')` | NOT NULL, DEFAULT `'UPI'` | External payment mode |
| `transaction_ref` | `VARCHAR(100)` | NULL | Optional UTR/reference |
| `source_type` | `ENUM('MANUAL','OPTIMIZED_SUGGESTION')` | NOT NULL, DEFAULT `'MANUAL'` | Origin |
| `status` | `ENUM('AWAITING_PROOF','PENDING','VERIFIED','REJECTED','CANCELLED')` | NOT NULL, DEFAULT `'AWAITING_PROOF'` | Synced with `settlement_allocations` |
| `payer_notes` | `VARCHAR(300)` | NULL | Payer note |
| `paid_date` | `DATE` | NOT NULL | External payment date |
| `reviewed_by` | `INT` | FK → `users(user_id)`, NULL | Must equal `payee_id` |
| `review_note` | `VARCHAR(300)` | NULL | Required on rejection |
| `reviewed_at` | `TIMESTAMP` | NULL | Review time |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Updated timestamp |
| *Table Constraint* | | CHECK (`payer_id <> payee_id`) | Cannot settle with self |

### 9. `settlement_allocations`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `allocation_id` | `BIGINT` | PK, AUTO_INCREMENT | Allocation ID |
| `settlement_id` | `INT` | FK → `settlements(settlement_id)`, NOT NULL | Parent settlement |
| `split_id` | `INT` | FK → `expense_splits(split_id)`, NOT NULL | Linked expense split |
| `allocation_role` | `ENUM('DIRECT','DEBTOR_OFFSET','CREDITOR_OFFSET')` | NOT NULL, DEFAULT `'DIRECT'` | Direct pairwise vs. M5 multi-hop offset |
| `allocated_amount` | `DECIMAL(10,2)` | NOT NULL, CHECK (`> 0`) | Portion applied to split |
| `allocation_status` | `ENUM('AWAITING_PROOF','PENDING','VERIFIED','REJECTED','CANCELLED')` | NOT NULL, DEFAULT `'AWAITING_PROOF'` | Only `VERIFIED` counts as completed payment |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Updated timestamp |
| *Table Constraint* | | UNIQUE (`settlement_id`, `split_id`, `allocation_role`) | Prevents duplicate allocation rows |

### 10. `payment_proofs`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `proof_id` | `INT` | PK, AUTO_INCREMENT | Proof ID |
| `settlement_id` | `INT` | FK → `settlements(settlement_id)`, NOT NULL | Linked settlement |
| `uploaded_by` | `INT` | FK → `users(user_id)`, NOT NULL | Must equal `payer_id` |
| `version_no` | `INT` | NOT NULL, DEFAULT `1`, CHECK (`>= 1`) | Increments on re-upload |
| `original_filename` | `VARCHAR(255)` | NOT NULL | Sanitized user filename |
| `stored_filename` | `VARCHAR(255)` | NOT NULL, UNIQUE | UUID filename on disk |
| `relative_path` | `VARCHAR(500)` | NOT NULL | Relative path inside `PROOF_STORAGE_DIR` |
| `mime_type` | `ENUM('image/jpeg','image/png','application/pdf')` | NOT NULL | Verified server-side |
| `file_size_bytes` | `BIGINT` | NOT NULL, CHECK (`> 0 AND <= 5242880`) | Strict 5 MB ceiling |
| `review_status` | `ENUM('PENDING','VERIFIED','REJECTED')` | NOT NULL, DEFAULT `'PENDING'` | Preserves rejected history |
| `reviewed_by` | `INT` | FK → `users(user_id)`, NULL | Must equal `payee_id` |
| `review_note` | `VARCHAR(300)` | NULL | Optional/rejection note |
| `reviewed_at` | `TIMESTAMP` | NULL | Review time |
| `uploaded_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Upload time |
| *Table Constraint* | | UNIQUE (`settlement_id`, `version_no`) | Unique sequential version per settlement |

### 11. `monthly_budgets`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `budget_id` | `INT` | PK, AUTO_INCREMENT | Budget ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `budget_year` | `SMALLINT` | NOT NULL, CHECK (`>= 2024`) | Year |
| `budget_month` | `TINYINT` | NOT NULL, CHECK (`BETWEEN 1 AND 12`) | Month `1–12` |
| `budget_amount` | `DECIMAL(10,2)` | NOT NULL, CHECK (`> 0`) | Agreed monthly limit (INR) |
| `exceeded_event_active` | `BOOLEAN` | NOT NULL, DEFAULT `FALSE` | Once-per-crossing guard; resets when spend `<= budget` |
| `last_exceeded_notified_at` | `TIMESTAMP` | NULL | Timestamp of latest alert |
| `updated_by` | `INT` | FK → `users(user_id)`, NOT NULL | `ADMIN` user |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |
| `updated_at` | `TIMESTAMP` | NOT NULL, ON UPDATE `CURRENT_TIMESTAMP` | Updated timestamp |
| *Table Constraint* | | UNIQUE (`household_id`, `budget_year`, `budget_month`) | One budget per household per month |

### 12. `notifications`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `notification_id` | `INT` | PK, AUTO_INCREMENT | Notification ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `recipient_id` | `INT` | FK → `users(user_id)`, NOT NULL | Target flatmate |
| `notification_type` | `ENUM('EXPENSE_ADDED','BUDGET_EXCEEDED','SETTLEMENT_PENDING','SETTLEMENT_VERIFIED','SETTLEMENT_REJECTED','ADMIN_TRANSFERRED')` | NOT NULL | Alert category |
| `title` | `VARCHAR(150)` | NOT NULL | Alert headline |
| `message` | `TEXT` | NOT NULL | Alert body |
| `expense_id` | `INT` | FK → `expenses(expense_id)`, NULL | Optional linked expense |
| `budget_id` | `INT` | FK → `monthly_budgets(budget_id)`, NULL | Optional linked budget |
| `settlement_id` | `INT` | FK → `settlements(settlement_id)`, NULL | Optional linked settlement |
| `is_read` | `BOOLEAN` | NOT NULL, DEFAULT `FALSE` | Read status |
| `read_at` | `TIMESTAMP` | NULL | Read timestamp |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Created timestamp |

### 13. `activity_logs`
| Column | Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `log_id` | `BIGINT` | PK, AUTO_INCREMENT | Log entry ID |
| `household_id` | `INT` | FK → `households(household_id)`, NOT NULL | Household ID |
| `actor_id` | `INT` | FK → `users(user_id)`, NOT NULL | Performing user |
| `entity_type` | `ENUM('HOUSEHOLD','MEMBER','INVITATION','EXPENSE','ADJUSTMENT','SETTLEMENT','ALLOCATION','PAYMENT_PROOF','BUDGET')` | NOT NULL | Entity affected |
| `entity_id` | `INT` | NOT NULL | Entity primary key |
| `action_type` | `VARCHAR(40)` | NOT NULL | Action verb (e.g., `CREATE`, `UPDATE`, `SOFT_DELETE`, `ADMIN_TRANSFER`, `VERIFY`, `REJECT`, `CANCEL`) |
| `summary` | `VARCHAR(500)` | NOT NULL | Human-readable timeline message |
| `old_values_json` | `JSON` | NULL | Optional pre-change snapshot |
| `new_values_json` | `JSON` | NULL | Optional post-change snapshot |
| `created_at` | `TIMESTAMP` | NOT NULL, DEFAULT `CURRENT_TIMESTAMP` | Immutable timestamp |

---

## Indexes (Defined in `database/02_indexes.sql`)
- `idx_hm_household_status` on `household_members(household_id, status)`
- `idx_inv_household_active` on `household_invitations(household_id, is_active)`
- `idx_expenses_household_date_deleted` on `expenses(household_id, expense_date, is_deleted)`
- `idx_expenses_ref` on `expenses(reference_expense_id)`
- `idx_splits_user_expense` on `expense_splits(user_id, expense_id)`
- `idx_settlements_household_status` on `settlements(household_id, status)`
- `idx_settlements_participants` on `settlements(payer_id, payee_id, status)`
- `idx_alloc_settlement` on `settlement_allocations(settlement_id, allocation_status)`
- `idx_alloc_split_status` on `settlement_allocations(split_id, allocation_status)`
- `idx_proofs_settlement` on `payment_proofs(settlement_id, version_no)`
- `idx_notif_recipient_read_time` on `notifications(recipient_id, is_read, created_at)`
- `idx_activity_household_time` on `activity_logs(household_id, created_at)`
