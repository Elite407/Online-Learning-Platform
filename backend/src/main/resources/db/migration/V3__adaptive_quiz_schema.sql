-- Adaptive AI Quiz Schema & Indexes (Phase 1A)

CREATE TABLE IF NOT EXISTS subtopics (
    id         SERIAL PRIMARY KEY,
    course_id  INTEGER      NOT NULL,
    parent_id  INTEGER,
    name       VARCHAR(120) NOT NULL,
    slug       VARCHAR(120) NOT NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_subtopics_course  FOREIGN KEY (course_id) REFERENCES courses(id)   ON DELETE CASCADE,
    CONSTRAINT fk_subtopics_parent  FOREIGN KEY (parent_id) REFERENCES subtopics(id) ON DELETE SET NULL,
    CONSTRAINT uq_subtopics_course_slug UNIQUE (course_id, slug)
);

CREATE TABLE IF NOT EXISTS question_subtopics (
    id          SERIAL PRIMARY KEY,
    question_id INTEGER      NOT NULL,
    subtopic_id INTEGER      NOT NULL,
    weight      NUMERIC(4,3) NOT NULL DEFAULT 1.000,
    source      VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_question_subtopics_question FOREIGN KEY (question_id) REFERENCES questions(id) ON DELETE CASCADE,
    CONSTRAINT fk_question_subtopics_subtopic FOREIGN KEY (subtopic_id) REFERENCES subtopics(id) ON DELETE CASCADE,
    CONSTRAINT uq_question_subtopics UNIQUE (question_id, subtopic_id),
    CONSTRAINT chk_question_subtopics_weight CHECK (weight > 0 AND weight <= 1),
    CONSTRAINT chk_question_subtopics_source CHECK (source IN ('MANUAL', 'AI_SUGGESTED', 'AI_CONFIRMED'))
);

CREATE TABLE IF NOT EXISTS student_subtopic_mastery (
    id              SERIAL PRIMARY KEY,
    student_id      INTEGER      NOT NULL,
    subtopic_id     INTEGER      NOT NULL,
    theta           NUMERIC(6,3) NOT NULL DEFAULT 0.000,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    correct_count   INTEGER      NOT NULL DEFAULT 0,
    half_life_days  NUMERIC(7,3) NOT NULL DEFAULT 1.000,
    last_seen_at    TIMESTAMP,
    last_correct_at TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_mastery_student  FOREIGN KEY (student_id)  REFERENCES users(id)     ON DELETE CASCADE,
    CONSTRAINT fk_mastery_subtopic FOREIGN KEY (subtopic_id) REFERENCES subtopics(id) ON DELETE CASCADE,
    CONSTRAINT uq_mastery_student_subtopic UNIQUE (student_id, subtopic_id),
    CONSTRAINT chk_mastery_half_life CHECK (half_life_days > 0)
);

CREATE TABLE IF NOT EXISTS question_stats (
    question_id    INTEGER PRIMARY KEY,
    elo_difficulty NUMERIC(6,3) NOT NULL DEFAULT 0.000,
    times_served   INTEGER      NOT NULL DEFAULT 0,
    times_correct  INTEGER      NOT NULL DEFAULT 0,
    avg_seconds    NUMERIC(8,2),
    updated_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_question_stats_question FOREIGN KEY (question_id) REFERENCES questions(id) ON DELETE CASCADE,
    CONSTRAINT chk_question_stats_counts CHECK (times_correct <= times_served)
);

CREATE TABLE IF NOT EXISTS subtopic_cooccurrence (
    subtopic_a_id INTEGER      NOT NULL,
    subtopic_b_id INTEGER      NOT NULL,
    score         NUMERIC(6,4) NOT NULL,
    computed_at   TIMESTAMP    NOT NULL DEFAULT NOW(),
    PRIMARY KEY (subtopic_a_id, subtopic_b_id),
    CONSTRAINT fk_cooccurrence_a FOREIGN KEY (subtopic_a_id) REFERENCES subtopics(id) ON DELETE CASCADE,
    CONSTRAINT fk_cooccurrence_b FOREIGN KEY (subtopic_b_id) REFERENCES subtopics(id) ON DELETE CASCADE,
    CONSTRAINT chk_cooccurrence_order CHECK (subtopic_a_id < subtopic_b_id)
);

CREATE TABLE IF NOT EXISTS adaptive_quiz_sessions (
    id               SERIAL PRIMARY KEY,
    attempt_id       INTEGER     NOT NULL,
    student_id       INTEGER     NOT NULL,
    course_id        INTEGER     NOT NULL,
    target_length    INTEGER     NOT NULL DEFAULT 10,
    questions_served INTEGER     NOT NULL DEFAULT 0,
    strategy_version VARCHAR(20) NOT NULL DEFAULT 'v1',
    status           VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    created_at       TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_adaptive_sessions_attempt FOREIGN KEY (attempt_id) REFERENCES quiz_attempts(id) ON DELETE CASCADE,
    CONSTRAINT fk_adaptive_sessions_student FOREIGN KEY (student_id) REFERENCES users(id)         ON DELETE CASCADE,
    CONSTRAINT fk_adaptive_sessions_course  FOREIGN KEY (course_id)  REFERENCES courses(id)       ON DELETE CASCADE,
    CONSTRAINT uq_adaptive_sessions_attempt UNIQUE (attempt_id),
    CONSTRAINT chk_adaptive_sessions_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'ABANDONED', 'EXPIRED')),
    CONSTRAINT chk_adaptive_sessions_length CHECK (target_length >= 1)
);

CREATE TABLE IF NOT EXISTS adaptive_served_questions (
    id                  SERIAL PRIMARY KEY,
    session_id          INTEGER      NOT NULL,
    question_id         INTEGER      NOT NULL,
    order_index         INTEGER      NOT NULL,
    predicted_p_correct NUMERIC(5,4),
    final_score         NUMERIC(8,4),
    score_breakdown     TEXT,
    source_tag          VARCHAR(40),
    served_at           TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_adaptive_served_session  FOREIGN KEY (session_id)  REFERENCES adaptive_quiz_sessions(id) ON DELETE CASCADE,
    CONSTRAINT fk_adaptive_served_question FOREIGN KEY (question_id) REFERENCES questions(id)              ON DELETE CASCADE,
    CONSTRAINT uq_adaptive_served_session_question UNIQUE (session_id, question_id)
);

CREATE INDEX IF NOT EXISTS idx_subtopics_course              ON subtopics(course_id);
CREATE INDEX IF NOT EXISTS idx_question_subtopics_subtopic   ON question_subtopics(subtopic_id);
CREATE INDEX IF NOT EXISTS idx_question_subtopics_question   ON question_subtopics(question_id);
CREATE INDEX IF NOT EXISTS idx_mastery_student_subtopic      ON student_subtopic_mastery(student_id, subtopic_id);
CREATE INDEX IF NOT EXISTS idx_mastery_student_updated       ON student_subtopic_mastery(student_id, updated_at);
CREATE INDEX IF NOT EXISTS idx_adaptive_sessions_student     ON adaptive_quiz_sessions(student_id, course_id, status);
CREATE INDEX IF NOT EXISTS idx_adaptive_served_session_order ON adaptive_served_questions(session_id, order_index);