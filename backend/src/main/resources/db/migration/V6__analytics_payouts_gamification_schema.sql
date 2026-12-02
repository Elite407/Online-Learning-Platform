-- =========================
-- Step 60 / FR-I47: Performance Report Export Audit Logs & Background Jobs
-- =========================
CREATE TABLE IF NOT EXISTS performance_export_logs (
    id                         SERIAL PRIMARY KEY,
    job_id                     VARCHAR(64)  NOT NULL UNIQUE,
    course_id                  INTEGER      NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    requested_by               INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    format                     VARCHAR(10)  NOT NULL,
    assessment_type            VARCHAR(20)  NOT NULL DEFAULT 'ALL',
    assessment_id              INTEGER,
    start_date                 TIMESTAMP,
    end_date                   TIMESTAMP,
    published_only             BOOLEAN      NOT NULL DEFAULT TRUE,
    include_completion_metrics BOOLEAN      NOT NULL DEFAULT TRUE,
    include_missed_topics      BOOLEAN      NOT NULL DEFAULT TRUE,
    execution_mode             VARCHAR(10)  NOT NULL DEFAULT 'SYNC',
    status                     VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    row_count                  INTEGER      NOT NULL DEFAULT 0,
    file_name                  VARCHAR(255),
    storage_key                VARCHAR(500),
    file_size_bytes            BIGINT,
    sha256_checksum            VARCHAR(64),
    error_message              TEXT,
    requested_at               TIMESTAMP    NOT NULL DEFAULT NOW(),
    started_at                 TIMESTAMP,
    completed_at               TIMESTAMP,
    downloaded_count           INTEGER      NOT NULL DEFAULT 0,
    last_downloaded_at         TIMESTAMP,
    CONSTRAINT chk_perf_export_format CHECK (format IN ('CSV', 'PDF')),
    CONSTRAINT chk_perf_export_mode CHECK (execution_mode IN ('SYNC', 'ASYNC')),
    CONSTRAINT chk_perf_export_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED'))
);

-- =========================
-- Step 62 / FR-I49: Instructor Payout History & Status (FR-PG08, FR-PG14, DR-PY09)
-- =========================
CREATE TABLE IF NOT EXISTS instructor_payouts (
    id                    SERIAL PRIMARY KEY,
    instructor_id         INTEGER        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    gateway_reference     VARCHAR(120)   NOT NULL UNIQUE,
    amount                NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    gross_royalty         NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    withholding_amount    NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    refund_debt_recovered NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    currency              VARCHAR(10)    NOT NULL DEFAULT 'INR',
    status                VARCHAR(20)    NOT NULL DEFAULT 'pending',
    pre_hold_status       VARCHAR(20),
    dispute_active        BOOLEAN        NOT NULL DEFAULT FALSE,
    dispute_reason        TEXT,
    status_reason         TEXT,
    bank_name             VARCHAR(120),
    ifsc_code             VARCHAR(32),
    masked_account        VARCHAR(40),
    earning_ids           TEXT,
    last_webhook_event_id VARCHAR(100),
    payout_date           TIMESTAMP      NOT NULL DEFAULT NOW(),
    settled_at            TIMESTAMP,
    held_at               TIMESTAMP,
    created_at            TIMESTAMP      NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMP      NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_instructor_payouts_status CHECK (status IN ('pending', 'successful', 'failed', 'delayed', 'held')),
    CONSTRAINT chk_instructor_payouts_amount CHECK (amount >= 0)
);

-- =========================
-- Step 63 / FR-I50: Instructor Payout Account Details & Tax Identity (DR-PY07)
-- =========================
CREATE TABLE IF NOT EXISTS instructor_payout_accounts (
    id                    SERIAL PRIMARY KEY,
    instructor_id         INTEGER      NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    account_type          VARCHAR(10)  NOT NULL,
    account_holder_name   VARCHAR(150) NOT NULL,
    name_match_verified   BOOLEAN      NOT NULL DEFAULT FALSE,
    gateway_account_token VARCHAR(120) NOT NULL,
    masked_account        VARCHAR(60)  NOT NULL,
    bank_name             VARCHAR(120),
    ifsc_code             VARCHAR(20),
    upi_provider          VARCHAR(60),
    masked_pan            VARCHAR(20)  NOT NULL,
    pan_hash              VARCHAR(64)  NOT NULL,
    gstin                 VARCHAR(20),
    tax_residency_country VARCHAR(10)  NOT NULL DEFAULT 'IN',
    details_fingerprint   VARCHAR(64)  NOT NULL,
    verification_status   VARCHAR(30)  NOT NULL DEFAULT 'PENDING',
    verification_version  INTEGER      NOT NULL DEFAULT 1,
    consent_given         BOOLEAN      NOT NULL DEFAULT FALSE,
    consent_given_at      TIMESTAMP,
    verified_by           INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    verified_at           TIMESTAMP,
    rejection_reason      TEXT,
    last_change_reason    TEXT,
    created_at            TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payout_account_type CHECK (account_type IN ('BANK', 'UPI')),
    CONSTRAINT chk_payout_account_status CHECK (verification_status IN ('PENDING', 'VERIFIED', 'REJECTED', 'REVERIFICATION_REQUIRED')),
    CONSTRAINT chk_payout_account_version CHECK (verification_version >= 1)
);

-- =========================
-- Step 64 / FR-I72: Immutable Instructor Payout & TDS Statements (FR-A25, DR-PY06)
-- =========================
CREATE TABLE IF NOT EXISTS instructor_payout_statements (
    id                           SERIAL PRIMARY KEY,
    statement_number             VARCHAR(80)    NOT NULL UNIQUE,
    statement_series_key         VARCHAR(64)    NOT NULL,
    version_number               INTEGER        NOT NULL DEFAULT 1,
    instructor_id                INTEGER        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    period_type                  VARCHAR(20)    NOT NULL DEFAULT 'MONTHLY',
    period_label                 VARCHAR(60)    NOT NULL,
    period_start                 TIMESTAMP      NOT NULL,
    period_end                   TIMESTAMP      NOT NULL,
    currency                     VARCHAR(10)    NOT NULL DEFAULT 'INR',
    gross_sales                  NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    refunds_amount               NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    net_sales                    NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    commission_rate              NUMERIC(6, 4)  NOT NULL DEFAULT 0.0000,
    base_commission              NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    commission_gst_rate          NUMERIC(6, 4)  NOT NULL DEFAULT 0.0000,
    commission_gst_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_commission             NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    gross_royalty                NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    tds_rate                     NUMERIC(6, 4)  NOT NULL DEFAULT 0.0000,
    tds_amount                   NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    adjustment_amount            NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    net_payable_amount           NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    confirmed_transactions_count INTEGER        NOT NULL DEFAULT 0,
    payouts_count                INTEGER        NOT NULL DEFAULT 0,
    paid_out_in_period           NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    masked_pan                   VARCHAR(20),
    masked_payout_account        VARCHAR(60),
    line_items_json              TEXT,
    status                       VARCHAR(20)    NOT NULL DEFAULT 'ISSUED',
    is_latest                    BOOLEAN        NOT NULL DEFAULT TRUE,
    supersedes_statement_id      INTEGER        REFERENCES instructor_payout_statements(id) ON DELETE SET NULL,
    correction_reason            TEXT,
    sha256_digest                VARCHAR(64)    NOT NULL,
    issued_by                    INTEGER        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    issued_at                    TIMESTAMP      NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_payout_statement_series_version UNIQUE (statement_series_key, version_number),
    CONSTRAINT chk_payout_statement_status CHECK (status IN ('ISSUED', 'SUPERSEDED')),
    CONSTRAINT chk_payout_statement_version CHECK (version_number >= 1)
);

CREATE OR REPLACE FUNCTION protect_issued_payout_statements() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' OR TG_OP = 'TRUNCATE' THEN
        RAISE EXCEPTION 'Issued payout statements are immutable and cannot be deleted (DR-PY06)';
    END IF;
    IF TG_OP = 'UPDATE' THEN
        IF NEW.statement_number IS DISTINCT FROM OLD.statement_number
            OR NEW.statement_series_key IS DISTINCT FROM OLD.statement_series_key
            OR NEW.version_number IS DISTINCT FROM OLD.version_number
            OR NEW.instructor_id IS DISTINCT FROM OLD.instructor_id
            OR NEW.period_start IS DISTINCT FROM OLD.period_start
            OR NEW.period_end IS DISTINCT FROM OLD.period_end
            OR NEW.gross_sales IS DISTINCT FROM OLD.gross_sales
            OR NEW.refunds_amount IS DISTINCT FROM OLD.refunds_amount
            OR NEW.net_sales IS DISTINCT FROM OLD.net_sales
            OR NEW.commission_rate IS DISTINCT FROM OLD.commission_rate
            OR NEW.total_commission IS DISTINCT FROM OLD.total_commission
            OR NEW.tds_rate IS DISTINCT FROM OLD.tds_rate
            OR NEW.tds_amount IS DISTINCT FROM OLD.tds_amount
            OR NEW.adjustment_amount IS DISTINCT FROM OLD.adjustment_amount
            OR NEW.net_payable_amount IS DISTINCT FROM OLD.net_payable_amount
            OR NEW.line_items_json IS DISTINCT FROM OLD.line_items_json
            OR NEW.sha256_digest IS DISTINCT FROM OLD.sha256_digest THEN
            RAISE EXCEPTION 'Issued payout statement financial figures are immutable; create a correction version instead (DR-PY06)';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_protect_payout_statements_row ON instructor_payout_statements;
CREATE TRIGGER trg_protect_payout_statements_row
    BEFORE UPDATE OR DELETE ON instructor_payout_statements
    FOR EACH ROW EXECUTE FUNCTION protect_issued_payout_statements();

DROP TRIGGER IF EXISTS trg_protect_payout_statements_truncate ON instructor_payout_statements;
CREATE TRIGGER trg_protect_payout_statements_truncate
    BEFORE TRUNCATE ON instructor_payout_statements
    FOR EACH STATEMENT EXECUTE FUNCTION protect_issued_payout_statements();

-- =========================
-- Step 65 / FR-I51: Admin Gamification Limits & Per-Course Gamification Rules
-- =========================
CREATE TABLE IF NOT EXISTS gamification_admin_limits (
    id                               SERIAL PRIMARY KEY,
    max_points_per_lecture           INTEGER   NOT NULL DEFAULT 50,
    max_points_per_quiz              INTEGER   NOT NULL DEFAULT 100,
    max_points_per_exam              INTEGER   NOT NULL DEFAULT 200,
    max_points_per_assignment        INTEGER   NOT NULL DEFAULT 100,
    max_points_per_discussion        INTEGER   NOT NULL DEFAULT 50,
    max_points_per_course_completion INTEGER   NOT NULL DEFAULT 500,
    max_points_per_daily_login       INTEGER   NOT NULL DEFAULT 25,
    max_streak_bonus_points          INTEGER   NOT NULL DEFAULT 100,
    min_streak_days                  INTEGER   NOT NULL DEFAULT 2,
    max_streak_days                  INTEGER   NOT NULL DEFAULT 365,
    max_badge_points_threshold       INTEGER   NOT NULL DEFAULT 10000,
    max_challenge_points_reward      INTEGER   NOT NULL DEFAULT 500,
    max_active_challenges_per_course INTEGER   NOT NULL DEFAULT 10,
    updated_by                       INTEGER   REFERENCES users(id) ON DELETE SET NULL,
    updated_at                       TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_gamif_admin_streak_bounds CHECK (min_streak_days >= 1 AND max_streak_days >= min_streak_days)
);

CREATE TABLE IF NOT EXISTS course_gamification_rules (
    id                          SERIAL PRIMARY KEY,
    course_id                   INTEGER   NOT NULL UNIQUE REFERENCES courses(id) ON DELETE CASCADE,
    gamification_enabled        BOOLEAN   NOT NULL DEFAULT TRUE,
    points_lecture_completed    INTEGER   NOT NULL DEFAULT 10,
    points_quiz_passed          INTEGER   NOT NULL DEFAULT 25,
    points_exam_passed          INTEGER   NOT NULL DEFAULT 50,
    points_assignment_submitted INTEGER   NOT NULL DEFAULT 20,
    points_discussion_post      INTEGER   NOT NULL DEFAULT 15,
    points_course_completed     INTEGER   NOT NULL DEFAULT 150,
    points_daily_login          INTEGER   NOT NULL DEFAULT 5,
    streak_enabled              BOOLEAN   NOT NULL DEFAULT TRUE,
    streak_milestone_days       INTEGER   NOT NULL DEFAULT 7,
    streak_bonus_points         INTEGER   NOT NULL DEFAULT 25,
    badges_enabled              BOOLEAN   NOT NULL DEFAULT TRUE,
    quiz_badge_min_passes       INTEGER   NOT NULL DEFAULT 1,
    badge_points_threshold      INTEGER   NOT NULL DEFAULT 100,
    badge_criteria_json         TEXT,
    leaderboard_enabled         BOOLEAN   NOT NULL DEFAULT TRUE,
    challenges_enabled          BOOLEAN   NOT NULL DEFAULT TRUE,
    leaderboard_alias_allowed   BOOLEAN   NOT NULL DEFAULT TRUE,
    leaderboard_force_alias     BOOLEAN   NOT NULL DEFAULT FALSE,
    leaderboard_top_limit       INTEGER   NOT NULL DEFAULT 20,
    updated_by                  INTEGER   REFERENCES users(id) ON DELETE SET NULL,
    created_at                  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at                  TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_course_gamif_top_limit CHECK (leaderboard_top_limit BETWEEN 5 AND 100)
);

-- =========================
-- Step 66 / FR-I52: Student Leaderboard Privacy Alias Preferences
-- =========================
CREATE TABLE IF NOT EXISTS student_leaderboard_preferences (
    id         SERIAL PRIMARY KEY,
    student_id INTEGER     NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id  INTEGER     REFERENCES courses(id) ON DELETE CASCADE,
    use_alias  BOOLEAN     NOT NULL DEFAULT FALSE,
    alias_name VARCHAR(40),
    updated_at TIMESTAMP   NOT NULL DEFAULT NOW()
);

-- =========================
-- Missing Indexes (Steps 58–66 from db/02-indexes.sql)
-- =========================
CREATE INDEX IF NOT EXISTS idx_lecture_progress_lecture_completed ON lecture_progress (lecture_id, completed_at);
CREATE INDEX IF NOT EXISTS idx_lecture_progress_student_completed ON lecture_progress (student_id, completed_at);
CREATE INDEX IF NOT EXISTS idx_lesson_progress_lesson_completed ON lesson_progress (lesson_id, completed_at);
CREATE INDEX IF NOT EXISTS idx_lesson_progress_student_completed ON lesson_progress (student_id, completed_at);
CREATE INDEX IF NOT EXISTS idx_enrollments_course_enrolled_at ON enrollments (course_id, enrolled_at DESC);
CREATE INDEX IF NOT EXISTS idx_quiz_attempt_answers_question_status ON quiz_attempt_answers (question_id, evaluation_status);
CREATE INDEX IF NOT EXISTS idx_exam_attempt_answers_question_marks ON exam_attempt_answers (question_id, marks_awarded);
CREATE INDEX IF NOT EXISTS idx_questions_course_topic ON questions (course_id, topic);
CREATE INDEX IF NOT EXISTS idx_perf_export_logs_course_requested ON performance_export_logs (course_id, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_perf_export_logs_user_requested ON performance_export_logs (requested_by, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_perf_export_logs_status ON performance_export_logs (status, requested_at DESC);
CREATE INDEX IF NOT EXISTS idx_payments_course_status_created ON payments (course_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_instructor_payouts_instructor_date ON instructor_payouts (instructor_id, payout_date DESC);
CREATE INDEX IF NOT EXISTS idx_instructor_payouts_instructor_status ON instructor_payouts (instructor_id, status, payout_date DESC);
CREATE INDEX IF NOT EXISTS idx_instructor_payouts_dispute_active ON instructor_payouts (dispute_active) WHERE dispute_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_instructor_earnings_instructor_status ON instructor_earnings (instructor_id, payout_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_instructor_payout_accounts_status ON instructor_payout_accounts (verification_status, updated_at ASC);
CREATE INDEX IF NOT EXISTS idx_payout_statements_instructor_period ON instructor_payout_statements (instructor_id, period_start DESC, version_number DESC);
CREATE INDEX IF NOT EXISTS idx_payout_statements_series_latest ON instructor_payout_statements (statement_series_key, is_latest);
CREATE INDEX IF NOT EXISTS idx_learning_challenges_course_active ON learning_challenges (course_id, is_active, start_date DESC);
CREATE UNIQUE INDEX IF NOT EXISTS uq_student_leaderboard_pref_course ON student_leaderboard_preferences (student_id, course_id) WHERE course_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_student_leaderboard_pref_global ON student_leaderboard_preferences (student_id) WHERE course_id IS NULL;
CREATE INDEX IF NOT EXISTS idx_student_leaderboard_pref_course_lookup ON student_leaderboard_preferences (course_id, student_id);