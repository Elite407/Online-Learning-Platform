-- FR-A04 (ADM-027): Admin & Sub-Admin Role Assignments with Permission Sets
CREATE TABLE IF NOT EXISTS admin_role_assignments (
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER     NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    admin_role  VARCHAR(30) NOT NULL,
    permissions TEXT        NOT NULL DEFAULT '',
    active      BOOLEAN     NOT NULL DEFAULT TRUE,
    assigned_by INTEGER     REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_admin_role_assignments_user_id ON admin_role_assignments(user_id);
