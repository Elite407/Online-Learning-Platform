-- ADM-031 (FR-A28) & ADM-030 (FR-A27):
-- Automated notification templates and platform-wide broadcast announcements
CREATE TABLE IF NOT EXISTS notification_templates (
    id              SERIAL PRIMARY KEY,
    template_key    VARCHAR(100) NOT NULL UNIQUE,
    name            VARCHAR(150) NOT NULL,
    channel         VARCHAR(20)  NOT NULL DEFAULT 'BOTH',
    subject         VARCHAR(255) NOT NULL,
    body_template   TEXT         NOT NULL,
    placeholders    VARCHAR(500),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    updated_by      INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS platform_announcements (
    id                SERIAL PRIMARY KEY,
    title             VARCHAR(255) NOT NULL,
    content           TEXT         NOT NULL,
    target_segment    VARCHAR(30)  NOT NULL DEFAULT 'ALL',
    target_course_id  INTEGER      REFERENCES courses(id) ON DELETE SET NULL,
    send_email        BOOLEAN      NOT NULL DEFAULT FALSE,
    status            VARCHAR(20)  NOT NULL DEFAULT 'SENT',
    recipient_count   INTEGER      NOT NULL DEFAULT 0,
    created_by        INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    sent_at           TIMESTAMP,
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notification_templates_key ON notification_templates(template_key);
CREATE INDEX IF NOT EXISTS idx_platform_announcements_segment ON platform_announcements(target_segment, status);
