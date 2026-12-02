-- =========================
-- Step 29 / FR-I40 & Step 30 / FR-I42: Course Discussions, Replies & Moderation
-- =========================
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS is_pinned BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS is_hidden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS moderation_status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS moderation_reason TEXT;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS moderated_by INTEGER REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS moderated_at TIMESTAMP;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS escalated_to_admin BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS escalation_reason TEXT;
ALTER TABLE course_discussions ADD COLUMN IF NOT EXISTS escalated_at TIMESTAMP;

CREATE TABLE IF NOT EXISTS course_discussion_replies (
    id                  SERIAL PRIMARY KEY,
    discussion_id       INTEGER      NOT NULL REFERENCES course_discussions(id) ON DELETE CASCADE,
    author_id           INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    body                TEXT         NOT NULL,
    is_instructor_reply BOOLEAN      NOT NULL DEFAULT FALSE,
    is_official_answer  BOOLEAN      NOT NULL DEFAULT FALSE,
    is_hidden           BOOLEAN      NOT NULL DEFAULT FALSE,
    is_deleted          BOOLEAN      NOT NULL DEFAULT FALSE,
    moderation_status   VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    moderation_reason   TEXT,
    moderated_by        INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    moderated_at        TIMESTAMP,
    escalated_to_admin  BOOLEAN      NOT NULL DEFAULT FALSE,
    escalation_reason   TEXT,
    escalated_at        TIMESTAMP,
    created_at          TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS discussion_moderation_logs (
    id                  SERIAL PRIMARY KEY,
    course_id           INTEGER      NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    discussion_id       INTEGER      REFERENCES course_discussions(id) ON DELETE SET NULL,
    reply_id            INTEGER      REFERENCES course_discussion_replies(id) ON DELETE SET NULL,
    target_type         VARCHAR(30)  NOT NULL,
    target_author_id    INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    moderator_id        INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    action              VARCHAR(50)  NOT NULL,
    reason              TEXT         NOT NULL,
    previous_content    TEXT,
    new_content         TEXT,
    escalated_to_admin  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- =========================
-- Missing Indexes from db/02-indexes.sql (Steps 29, 30, 43, 57)
-- =========================
CREATE INDEX IF NOT EXISTS idx_course_discussions_course_pinned_created
    ON course_discussions (course_id, is_pinned DESC, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_course_discussions_course_answered
    ON course_discussions (course_id, is_answered, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_course_discussions_moderation
    ON course_discussions (course_id, moderation_status, escalated_to_admin);
CREATE INDEX IF NOT EXISTS idx_course_discussion_replies_discussion
    ON course_discussion_replies (discussion_id, created_at ASC);
CREATE INDEX IF NOT EXISTS idx_discussion_moderation_logs_course
    ON discussion_moderation_logs (course_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_discussion_moderation_logs_escalated
    ON discussion_moderation_logs (escalated_to_admin, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_enrollments_enrolled_at
    ON enrollments (enrolled_at DESC);

CREATE INDEX IF NOT EXISTS idx_quiz_attempts_perf_agg
    ON quiz_attempts (quiz_id, is_published, obtained_marks);
CREATE INDEX IF NOT EXISTS idx_exam_attempts_perf_agg
    ON exam_attempts (exam_id, is_published, obtained_marks);