-- ADM-035, ADM-036, ADM-037, ADM-038 (FR-A11 to FR-A14): Content moderation reports & queue
CREATE TABLE IF NOT EXISTS content_reports (
    id              SERIAL PRIMARY KEY,
    target_type     VARCHAR(30)  NOT NULL,
    target_id       INTEGER      NOT NULL,
    author_id       INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    reporter_id     INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    reason          TEXT         NOT NULL,
    severity        VARCHAR(20)  NOT NULL DEFAULT 'MEDIUM',
    severity_rank   INTEGER      NOT NULL DEFAULT 2,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    moderator_id    INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    moderator_notes TEXT,
    resolved_at     TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_content_reports_queue ON content_reports(status, severity_rank DESC, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_content_reports_target ON content_reports(target_type, target_id);
