-- ADM-033 (FR-A02): Support soft-deleting and anonymizing users instead of hard delete
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_account_status;
ALTER TABLE users ADD CONSTRAINT chk_users_account_status
    CHECK (account_status IN ('active', 'pending', 'suspended', 'rejected', 'deleted'));

CREATE INDEX IF NOT EXISTS idx_users_is_deleted ON users(is_deleted);
