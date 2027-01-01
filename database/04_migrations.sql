-- ============================================================================
-- SplitSphere Additive Migration (v2.2)
-- Safe to run on an existing `splitsphere` database without deleting data.
-- Adds:
--   1. users.upi_id                 (nullable UPI VPA for receiving payments)
--   2. users.email_verified         (marks ALL existing users as verified = TRUE;
--                                    new registrations explicitly insert FALSE)
--   3. payment_proofs.file_sha256   (nullable SHA-256 hex digest for duplicate detection)
--   4. settlements UTR index        (fast duplicate 12-digit UTR checks)
--   5. email_verification_otps      (6-digit hashed OTPs, expiry, attempts, resend)
--
-- Note: `settlements.payment_method` ENUM keeps 'BANK_TRANSFER' and 'OTHER' so
--       existing historical records remain valid and readable, while the API
--       rejects them for new payments.
-- ============================================================================

USE splitsphere;

-- 1 & 2. users: add upi_id and email_verified (default TRUE on alter so existing accounts are marked verified)
ALTER TABLE users
    ADD COLUMN upi_id VARCHAR(100) NULL AFTER phone,
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE AFTER is_active;

-- Ensure new registrations default to FALSE at DB level too (existing rows remain TRUE)
UPDATE users SET email_verified = TRUE WHERE email_verified = FALSE;
ALTER TABLE users
    MODIFY COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;

-- 3. payment_proofs: add SHA-256 hash column with unique constraint (NULLs allowed for pre-existing proofs)
ALTER TABLE payment_proofs
    ADD COLUMN file_sha256 CHAR(64) NULL AFTER file_size_bytes,
    ADD CONSTRAINT uq_proofs_sha256 UNIQUE (file_sha256);

-- 4. settlements: index on transaction_ref for duplicate UTR checks (does not fail on historical rows)
CREATE INDEX idx_settlements_transaction_ref
    ON settlements (transaction_ref);

-- 5. email_verification_otps: hashed 6-digit OTP verification table
CREATE TABLE IF NOT EXISTS email_verification_otps (
    otp_id        INT          AUTO_INCREMENT PRIMARY KEY,
    user_id       INT          NOT NULL,
    otp_hash      CHAR(64)     NOT NULL,
    expires_at    TIMESTAMP    NOT NULL,
    attempts_used INT          NOT NULL DEFAULT 0,
    max_attempts  INT          NOT NULL DEFAULT 5,
    consumed_at   TIMESTAMP    NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_email_otp_user_created (user_id, created_at),
    CONSTRAINT fk_email_otp_user FOREIGN KEY (user_id)
        REFERENCES users (user_id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
