-- ADM-027 (FR-A04): Support sub_admin role and granular admin permission sets
ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_users_role;
ALTER TABLE users ADD CONSTRAINT chk_users_role
    CHECK (role IN ('student', 'instructor', 'admin', 'sub_admin'));

CREATE TABLE IF NOT EXISTS user_admin_permissions (
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER     NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission  VARCHAR(80) NOT NULL,
    granted_by  INTEGER     REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_admin_permission UNIQUE (user_id, permission)
);

CREATE INDEX IF NOT EXISTS idx_user_admin_permissions_user_id ON user_admin_permissions(user_id);
