-- ============================================================
-- Online Learning Platform — Sprint 1 Schema
-- Run this FIRST. Creates all tables from scratch.
-- ============================================================

-- Clean slate (safe to re-run during development)
DROP TABLE IF EXISTS course_announcements CASCADE;
DROP TABLE IF EXISTS notifications CASCADE;
DROP TABLE IF EXISTS quiz_attempt_answers CASCADE;
DROP TABLE IF EXISTS quiz_attempts CASCADE;
DROP TABLE IF EXISTS quiz_questions CASCADE;
DROP TABLE IF EXISTS questions CASCADE;
DROP TABLE IF EXISTS quizzes CASCADE;
DROP TABLE IF EXISTS course_association_requests CASCADE;
DROP TABLE IF EXISTS lessons CASCADE;
DROP TABLE IF EXISTS course_sections CASCADE;
DROP TABLE IF EXISTS course_modules CASCADE;
DROP TABLE IF EXISTS course_prerequisites CASCADE;
DROP TABLE IF EXISTS course_instructors CASCADE;
DROP TABLE IF EXISTS lecture_progress CASCADE;
DROP TABLE IF EXISTS bookmarks CASCADE;
DROP TABLE IF EXISTS reviews CASCADE;
DROP TABLE IF EXISTS enrollments CASCADE;
DROP TABLE IF EXISTS lectures CASCADE;
DROP TABLE IF EXISTS instructor_upload_history CASCADE;
DROP TABLE IF EXISTS instructor_credentials CASCADE;
DROP TABLE IF EXISTS instructor_profiles CASCADE;
DROP TABLE IF EXISTS student_profiles CASCADE;
DROP TABLE IF EXISTS courses CASCADE;
DROP TABLE IF EXISTS users CASCADE;

-- =========================
-- TABLE: users
-- =========================
-- Stores both students and instructors in one table.
-- The 'role' column distinguishes them.
-- Admin role is NOT needed this sprint.

CREATE TABLE users (
    id              SERIAL PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    email           VARCHAR(255) UNIQUE NOT NULL,
    phone_number    VARCHAR(20) UNIQUE,
    phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    account_status  VARCHAR(20)  NOT NULL DEFAULT 'active',
    -- ADM-033 (FR-A02): Track soft-deleted and anonymized user accounts
    is_deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    deleted_at      TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),

    -- Enforce that role is one of the allowed values
    -- ADM-027 (FR-A04): Include sub_admin for delegated permission-scoped administration
    CONSTRAINT chk_users_role CHECK (role IN ('student', 'instructor', 'admin', 'sub_admin')),

    -- Enforce account lifecycle status
    CONSTRAINT chk_users_account_status CHECK (account_status IN ('active', 'pending', 'suspended', 'rejected', 'deleted'))
);

-- Why VARCHAR for role instead of ENUM?
-- PostgreSQL ENUMs are hard to alter later (adding 'admin' in Sprint 2
-- would require ALTER TYPE). A VARCHAR with a CHECK constraint is
-- easier to extend: just ALTER the CHECK constraint.


-- =========================
-- TABLE: courses
-- =========================
-- Each course belongs to exactly one instructor.
-- Status: 'draft' means only associated instructors and admins see it.
--         'pending_review' means submitted for admin approval.
--         'published' means students can see it in the catalog.
--         'archived' means hidden from catalog while preserving data.
--         'rejected' means returned by admin with feedback.

CREATE TABLE courses (
    id              SERIAL PRIMARY KEY,
    instructor_id   INTEGER      NOT NULL,
    title           VARCHAR(200) NOT NULL,
    description     TEXT,
    category        VARCHAR(100) NOT NULL DEFAULT 'General',
    learning_outcomes TEXT,
    status          VARCHAR(20)  NOT NULL DEFAULT 'draft',
    rejection_reason TEXT,
    price           NUMERIC(10, 2) NOT NULL DEFAULT 0.00,
    discount_type   VARCHAR(20),
    discount_value  NUMERIC(10, 2) DEFAULT 0.00,
    discount_start_date TIMESTAMP,
    discount_end_date   TIMESTAMP,
    enrollment_limit INTEGER,
    is_deleted      BOOLEAN      NOT NULL DEFAULT FALSE,
    deleted_at      TIMESTAMP,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_courses_instructor
        FOREIGN KEY (instructor_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_courses_status CHECK (status IN ('draft', 'pending_review', 'published', 'archived', 'rejected'))
);

-- ON DELETE CASCADE: If an instructor account is deleted, their courses
-- are also deleted. This is acceptable for Sprint 1. In production you
-- might want RESTRICT or soft-delete instead.


-- =========================
-- TABLE: course_instructors
-- =========================
-- Many-to-many relationship supporting co-instructors and ownership (FR-I05, FR-I59)
CREATE TABLE course_instructors (
    id            SERIAL PRIMARY KEY,
    course_id     INTEGER NOT NULL,
    instructor_id INTEGER NOT NULL,
    role          VARCHAR(50) NOT NULL DEFAULT 'owner',
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_course_instructors_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_course_instructors_user
        FOREIGN KEY (instructor_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_course_instructor
        UNIQUE (course_id, instructor_id),

    CONSTRAINT chk_course_instructor_role
        CHECK (role IN ('owner', 'co-instructor', 'OWNER', 'CO_INSTRUCTOR'))
);


-- =========================
-- TABLE: course_association_requests
-- =========================
-- Instructor requests to join existing courses as co-instructors (FR-I58, FR-I59)
CREATE TABLE course_association_requests (
    id             SERIAL PRIMARY KEY,
    course_id      INTEGER     NOT NULL,
    instructor_id  INTEGER     NOT NULL,
    requested_role VARCHAR(50) NOT NULL DEFAULT 'co-instructor',
    message        TEXT,
    status         VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    admin_notes    TEXT,
    reviewed_by    INTEGER,
    reviewed_at    TIMESTAMP,
    created_at     TIMESTAMP   NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP   NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_assoc_req_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_assoc_req_instructor
        FOREIGN KEY (instructor_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_assoc_req_reviewer
        FOREIGN KEY (reviewed_by)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_assoc_req_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),

    CONSTRAINT chk_assoc_req_role
        CHECK (requested_role IN ('co-instructor'))
);


-- =========================
-- TABLE: course_prerequisites
-- =========================
-- Structured prerequisite requirements for courses and skills (FR-I05)
-- Reusable for student enrollment eligibility verification.
CREATE TABLE course_prerequisites (
    id                  SERIAL PRIMARY KEY,
    course_id           INTEGER NOT NULL,
    prerequisite_type   VARCHAR(20) NOT NULL DEFAULT 'SKILL',
    required_course_id  INTEGER,
    title               VARCHAR(200) NOT NULL,
    description         VARCHAR(500),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_course_prerequisites_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_course_prerequisites_required_course
        FOREIGN KEY (required_course_id)
        REFERENCES courses(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_course_prerequisite_type
        CHECK (prerequisite_type IN ('COURSE', 'SKILL'))
);


-- =========================
-- TABLE: course_modules
-- =========================
-- Course hierarchy Level 1: Modules grouping content within a course (FR-I06)
CREATE TABLE course_modules (
    id          SERIAL PRIMARY KEY,
    course_id   INTEGER      NOT NULL,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    order_index INTEGER      NOT NULL DEFAULT 0,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_course_modules_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE
);


-- =========================
-- TABLE: course_sections
-- =========================
-- Course hierarchy Level 2: Sections dividing a module into logical topics (FR-I06)
CREATE TABLE course_sections (
    id          SERIAL PRIMARY KEY,
    module_id   INTEGER      NOT NULL,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    order_index INTEGER      NOT NULL DEFAULT 0,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_course_sections_module
        FOREIGN KEY (module_id)
        REFERENCES course_modules(id)
        ON DELETE CASCADE
);


-- =========================
-- TABLE: lessons
-- =========================
-- Course hierarchy Level 3: Individual learning units with specific types (FR-I06)
-- Extensible for quizzes, assignments, materials, and SCORM/xAPI packaging (DR-14)
CREATE TABLE lessons (
    id               SERIAL PRIMARY KEY,
    section_id       INTEGER      NOT NULL,
    title            VARCHAR(200) NOT NULL,
    lesson_type      VARCHAR(50)  NOT NULL DEFAULT 'VIDEO',
    content          TEXT,
    content_url      VARCHAR(500),
    duration_minutes INTEGER,
    order_index      INTEGER      NOT NULL DEFAULT 0,
    metadata         TEXT,
    release_at       TIMESTAMP,
    is_released      BOOLEAN      NOT NULL DEFAULT TRUE,
    time_zone        VARCHAR(50)  DEFAULT 'Asia/Kolkata',
    created_at       TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_lessons_section
        FOREIGN KEY (section_id)
        REFERENCES course_sections(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_lesson_type
        CHECK (lesson_type IN ('VIDEO', 'MATERIAL', 'QUIZ', 'ASSIGNMENT'))
);


-- =========================
-- TABLE: lectures
-- =========================
-- Each lecture belongs to exactly one course.
-- A lecture is a YouTube link (no file upload this sprint).
-- order_index controls the display order within a course.

CREATE TABLE lectures (
    id              SERIAL PRIMARY KEY,
    course_id       INTEGER      NOT NULL,
    title           VARCHAR(200) NOT NULL,
    youtube_url     VARCHAR(500) NOT NULL,
    video_id        VARCHAR(20),
    order_index     INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_lectures_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE
);

-- video_id: The extracted YouTube video ID (e.g., 'dQw4w9WgXcQ').
-- The backend should extract this from youtube_url at insert time.
-- Storing it separately makes it trivial to build embed URLs and
-- thumbnail URLs on the frontend without parsing every time.
--
-- ON DELETE CASCADE: If a course is deleted, its lectures go too.


-- =========================
-- TABLE: enrollments
-- =========================
-- Join table between students and courses.
-- A student can enroll in many courses; a course can have many students.
-- No payment this sprint — enrollment is free and instant.

CREATE TABLE enrollments (
    id              SERIAL PRIMARY KEY,
    student_id      INTEGER      NOT NULL,
    course_id       INTEGER      NOT NULL,
    enrolled_at     TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_enrollments_student
        FOREIGN KEY (student_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_enrollments_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    -- Prevent the same student from enrolling in the same course twice
    CONSTRAINT uq_enrollment UNIQUE (student_id, course_id)
);


-- =========================
-- TABLE: reviews
-- =========================
CREATE TABLE reviews (
    id          SERIAL PRIMARY KEY,
    student_id  INTEGER  NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id   INTEGER  NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    rating      INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment     TEXT,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (student_id, course_id)
);

-- =========================
-- TABLE: bookmarks
-- =========================
CREATE TABLE bookmarks (
    id          SERIAL PRIMARY KEY,
    student_id  INTEGER   NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id   INTEGER   NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (student_id, course_id)
);

-- =========================
-- TABLE: student_profiles
-- =========================
CREATE TABLE student_profiles (
    id              SERIAL PRIMARY KEY,
    student_id      INT NOT NULL UNIQUE,
    education_level VARCHAR(100),
    interests       VARCHAR(1000),
    learning_goals  VARCHAR(1000),
    bio             VARCHAR(2000),
    updated_at      TIMESTAMP,
    CONSTRAINT fk_student_profiles_user FOREIGN KEY (student_id) REFERENCES users(id) ON DELETE CASCADE
);

-- =========================
-- TABLE: instructor_profiles
-- =========================
CREATE TABLE instructor_profiles (
    id                  SERIAL PRIMARY KEY,
    instructor_id       INTEGER NOT NULL UNIQUE,
    qualifications      TEXT,
    expertise_areas     TEXT,
    bio                 TEXT,
    profile_picture_url VARCHAR(500),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_instructor_profiles_user FOREIGN KEY (instructor_id) REFERENCES users(id) ON DELETE CASCADE
);

-- =========================
-- TABLE: instructor_credentials
-- =========================
-- Stores private credential verification documents (degrees, certificates, identity)
-- uploaded by instructors. Access is restricted to the owning instructor and admins.
CREATE TABLE instructor_credentials (
    id                 SERIAL PRIMARY KEY,
    instructor_id      INTEGER NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    stored_file_name   VARCHAR(255) NOT NULL,
    content_type       VARCHAR(100) NOT NULL,
    file_size          BIGINT NOT NULL,
    document_type      VARCHAR(100) NOT NULL DEFAULT 'CREDENTIAL',
    status             VARCHAR(50) NOT NULL DEFAULT 'ACTIVE',
    uploaded_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_instructor_credentials_user
        FOREIGN KEY (instructor_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_credential_status
        CHECK (status IN ('ACTIVE', 'REPLACED', 'DELETED'))
);

-- =========================
-- TABLE: instructor_upload_history
-- =========================
-- Audit trail tracking upload, replacement, and deletion lifecycle events
-- for instructor profile pictures and credential documents.
CREATE TABLE instructor_upload_history (
    id                 SERIAL PRIMARY KEY,
    instructor_id      INTEGER NOT NULL,
    category           VARCHAR(50) NOT NULL,
    action             VARCHAR(50) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    stored_file_name   VARCHAR(255) NOT NULL,
    content_type       VARCHAR(100) NOT NULL,
    file_size          BIGINT NOT NULL,
    details            TEXT,
    created_at         TIMESTAMP NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_instructor_upload_history_user
        FOREIGN KEY (instructor_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT chk_upload_category
        CHECK (category IN ('PROFILE_PICTURE', 'CREDENTIAL')),

    CONSTRAINT chk_upload_action
        CHECK (action IN ('UPLOADED', 'REPLACED', 'DELETED'))
);

-- =========================
-- TABLE: lecture_progress
-- =========================
CREATE TABLE lecture_progress (
    id                         SERIAL PRIMARY KEY,
    student_id                 INTEGER   NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lecture_id                 INTEGER   NOT NULL REFERENCES lectures(id) ON DELETE CASCADE,
    completed_at               TIMESTAMP NOT NULL DEFAULT NOW(),
    playback_position_seconds  INTEGER   NOT NULL DEFAULT 0,
    UNIQUE (student_id, lecture_id)
);


-- =========================
-- TABLE: lecture_materials (FR-S14, FR-I14)
-- =========================
CREATE TABLE IF NOT EXISTS lecture_materials (
    id                SERIAL PRIMARY KEY,
    lecture_id        INTEGER REFERENCES lectures(id) ON DELETE CASCADE,
    lesson_id         INTEGER REFERENCES lessons(id) ON DELETE CASCADE,
    module_id         INTEGER REFERENCES course_modules(id) ON DELETE CASCADE,
    uploader_id       INTEGER REFERENCES users(id) ON DELETE SET NULL,
    title             VARCHAR(255) NOT NULL,
    original_filename VARCHAR(255),
    file_url          VARCHAR(500) NOT NULL,
    file_type         VARCHAR(50) NOT NULL DEFAULT 'pdf',
    mime_type         VARCHAR(100),
    file_size_bytes   BIGINT,
    is_downloadable   BOOLEAN NOT NULL DEFAULT FALSE,
    scan_status       VARCHAR(30) NOT NULL DEFAULT 'CLEAN',
    order_index       INTEGER NOT NULL DEFAULT 1,
    deleted_at        TIMESTAMP,
    release_at        TIMESTAMP,
    is_released       BOOLEAN NOT NULL DEFAULT TRUE,
    time_zone         VARCHAR(50) DEFAULT 'Asia/Kolkata',
    created_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW()
);

-- =========================
-- TABLE: lecture_bookmarks (FR-S17)
-- =========================
CREATE TABLE IF NOT EXISTS lecture_bookmarks (
    id                SERIAL PRIMARY KEY,
    student_id        INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lecture_id        INTEGER NOT NULL REFERENCES lectures(id) ON DELETE CASCADE,
    created_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_student_lecture_bookmark UNIQUE (student_id, lecture_id)
);
-- Simulated payments. Apply on a disposable DB first, then reviewed Neon dev migration.
CREATE TABLE IF NOT EXISTS payments (amount numeric(10,2) not null, course_id integer not null REFERENCES courses(id), discount_amount numeric(10,2), id integer generated by default as identity, instructor_earning numeric(10,2), platform_fee numeric(10,2), refund_amount numeric(10,2), risk_score integer, student_id integer not null REFERENCES users(id), wallet_amount_used numeric(10,2), created_at timestamp(6) not null, updated_at timestamp(6) not null, currency varchar(10) not null, refund_status varchar(20), status varchar(20) not null, coupon_code varchar(50), payment_method varchar(50), invoice_number varchar(100), order_id varchar(100) not null unique, payment_id varchar(100), failure_reason TEXT, refund_reason TEXT, signature varchar(255), primary key (id));
CREATE TABLE IF NOT EXISTS wallets (balance numeric(10,2) not null, id integer generated by default as identity, student_id integer not null REFERENCES users(id) unique, updated_at timestamp(6) not null, primary key (id));
CREATE TABLE IF NOT EXISTS wallet_transactions (amount numeric(10,2) not null, id integer generated by default as identity, wallet_id integer not null REFERENCES wallets(id), created_at timestamp(6) not null, type varchar(20) not null, description varchar(255) not null, primary key (id));
CREATE TABLE IF NOT EXISTS coupons (fixed_discount_amount numeric(10,2), discount_percentage numeric(5,2) not null, id integer generated by default as identity, is_active boolean, max_discount_amount numeric(10,2), min_order_amount numeric(10,2), times_used integer, usage_limit integer, created_at timestamp(6) not null, valid_until timestamp(6) not null, code varchar(50) not null unique, primary key (id));
CREATE TABLE IF NOT EXISTS coupon_usages (coupon_id integer not null REFERENCES coupons(id), discount_applied numeric(10,2) not null, id integer generated by default as identity, student_id integer not null REFERENCES users(id), used_at timestamp(6) not null, order_id varchar(100) not null, primary key (id));
CREATE TABLE IF NOT EXISTS refunds (amount numeric(10,2) not null, id integer generated by default as identity, payment_id integer not null REFERENCES payments(id), created_at timestamp(6) not null, status varchar(20) not null, razorpay_refund_id varchar(100) not null unique, reason TEXT, primary key (id));
CREATE TABLE IF NOT EXISTS instructor_earnings (course_id integer not null REFERENCES courses(id), gross_amount numeric(10,2) not null, id integer generated by default as identity, instructor_id integer not null REFERENCES users(id), net_instructor_earning numeric(10,2) not null, payment_id integer not null REFERENCES payments(id), platform_commission numeric(10,2) not null, created_at timestamp(6) not null, payout_status varchar(20) not null, primary key (id));
CREATE TABLE IF NOT EXISTS webhook_events (id integer generated by default as identity, processed_at timestamp(6) not null, event_type varchar(50) not null, event_id varchar(100) not null unique, payload TEXT, primary key (id));
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS fixed_discount_amount NUMERIC(10,2);

-- Payment audit hardening; incremental migration is also supplied.
-- Apply only after 20261110-payment-claims.sql. No automatic Hibernate DDL.
-- Indefinite retention: no scheduled deletion. Operators must maintain verified backups.
BEGIN;
CREATE TABLE IF NOT EXISTS financial_ledger (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    table_name text NOT NULL,
    operation text NOT NULL,
    database_actor text NOT NULL DEFAULT session_user,
    recorded_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    old_record jsonb,
    new_record jsonb
);
CREATE INDEX IF NOT EXISTS idx_financial_ledger_recorded_at ON financial_ledger(recorded_at);
CREATE OR REPLACE FUNCTION protect_financial_history() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Financial history is append-only; corrections require new entries';
END;
$$;
DROP TRIGGER IF EXISTS protect_financial_ledger ON financial_ledger;
CREATE TRIGGER protect_financial_ledger BEFORE UPDATE OR DELETE OR TRUNCATE ON financial_ledger
FOR EACH STATEMENT EXECUTE FUNCTION protect_financial_history();
DROP TRIGGER IF EXISTS protect_webhook_history ON webhook_events;
CREATE TRIGGER protect_webhook_history BEFORE UPDATE OR DELETE OR TRUNCATE ON webhook_events
FOR EACH STATEMENT EXECUTE FUNCTION protect_financial_history();
CREATE OR REPLACE FUNCTION public.record_financial_change() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public AS $$
BEGIN
    IF TG_TABLE_SCHEMA <> 'public' OR TG_RELID NOT IN ('public.payments'::regclass,'public.refunds'::regclass,'public.instructor_earnings'::regclass,'public.wallets'::regclass,'public.wallet_transactions'::regclass,'public.coupons'::regclass,'public.coupon_usages'::regclass) THEN
        RAISE EXCEPTION 'Unexpected financial audit source';
    END IF;
    INSERT INTO public.financial_ledger(table_name, operation, old_record, new_record)
    VALUES(TG_TABLE_NAME,TG_OP,
      CASE WHEN TG_OP IN ('UPDATE','DELETE') THEN to_jsonb(OLD) - 'signature' ELSE NULL END,
      CASE WHEN TG_OP IN ('INSERT','UPDATE') THEN to_jsonb(NEW) - 'signature' ELSE NULL END);
    RETURN NULL;
END;
$$;
DO $$ DECLARE item text; BEGIN
    FOREACH item IN ARRAY ARRAY['payments','refunds','instructor_earnings','wallets','wallet_transactions','coupons','coupon_usages'] LOOP
        EXECUTE format('DROP TRIGGER IF EXISTS financial_history ON %I',item);
        EXECUTE format('CREATE TRIGGER financial_history AFTER INSERT OR UPDATE OR DELETE ON %I FOR EACH ROW EXECUTE FUNCTION record_financial_change()',item);
        EXECUTE format('DROP TRIGGER IF EXISTS prevent_financial_truncate ON %I',item);
        EXECUTE format('CREATE TRIGGER prevent_financial_truncate BEFORE TRUNCATE ON %I FOR EACH STATEMENT EXECUTE FUNCTION protect_financial_history()',item);
    END LOOP;
END $$;

-- Step 14 / FR-I64: Content Ownership Declarations
CREATE TABLE IF NOT EXISTS content_declarations (
    id SERIAL PRIMARY KEY,
    course_id INT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    lesson_id INT REFERENCES lessons(id) ON DELETE CASCADE,
    instructor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    declaration_text TEXT NOT NULL,
    license_type VARCHAR(50) NOT NULL,
    source_attribution TEXT,
    declared_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    takedown_status VARCHAR(30) NOT NULL DEFAULT 'NONE',
    takedown_reason TEXT,
    takedown_flagged_at TIMESTAMP,
    instructor_response TEXT,
    instructor_responded_at TIMESTAMP,
    resolved_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMIT;

-- =========================
-- FR-I19: QUIZZES, QUESTIONS & QUIZ_QUESTIONS
-- =========================
-- Quizzes linked to a Course or Module, with optional Lesson position.
CREATE TABLE quizzes (
    id                 SERIAL PRIMARY KEY,
    course_id          INTEGER       NOT NULL,
    module_id          INTEGER,
    lesson_id          INTEGER,
    created_by         INTEGER,
    title              VARCHAR(200)  NOT NULL,
    description        TEXT,
    instructions       TEXT,
    status             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    total_marks         NUMERIC(8,2)  NOT NULL DEFAULT 0.00,
    passing_marks       NUMERIC(8,2),
    time_limit_minutes  INTEGER,
    number_of_questions INTEGER,
    max_attempts        INTEGER       NOT NULL DEFAULT 1,
    available_from      TIMESTAMP,
    available_until     TIMESTAMP,
    negative_marking    BOOLEAN       NOT NULL DEFAULT FALSE,
    partial_marking     BOOLEAN       NOT NULL DEFAULT FALSE,
    numeric_tolerance   NUMERIC(8,2)  DEFAULT 0.00,
    feedback_released   BOOLEAN       NOT NULL DEFAULT TRUE,
    show_correct_answers BOOLEAN      NOT NULL DEFAULT TRUE,
    show_feedback       BOOLEAN       NOT NULL DEFAULT TRUE,
    answer_release_timing VARCHAR(30) NOT NULL DEFAULT 'IMMEDIATELY',
    is_exam             BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMP     NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP     NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_quizzes_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_quizzes_module
        FOREIGN KEY (module_id)
        REFERENCES course_modules(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_quizzes_lesson
        FOREIGN KEY (lesson_id)
        REFERENCES lessons(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_quizzes_created_by
        FOREIGN KEY (created_by)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_quiz_status
        CHECK (status IN ('DRAFT', 'PUBLISHED')),

    CONSTRAINT chk_quiz_max_attempts
        CHECK (max_attempts >= 1),

    CONSTRAINT chk_quiz_availability_window
        CHECK (available_from IS NULL OR available_until IS NULL OR available_from < available_until)
);

-- Reusable Questions table (extensible for FR-I21 question types, FR-I22 marking schemes, FR-I24 question bank)
CREATE TABLE questions (
    id                      SERIAL PRIMARY KEY,
    course_id               INTEGER,
    created_by              INTEGER,
    question_text           TEXT          NOT NULL,
    question_type           VARCHAR(30)   NOT NULL DEFAULT 'MULTIPLE_CHOICE',
    options_json            TEXT,
    correct_answer          TEXT,
    default_marks           NUMERIC(8,2)  NOT NULL DEFAULT 1.00,
    negative_marks          NUMERIC(8,2)  NOT NULL DEFAULT 0.00,
    numerical_tolerance     NUMERIC(8,2)  DEFAULT 0.00,
    grading_rubric          TEXT,
    requires_manual_grading BOOLEAN       NOT NULL DEFAULT FALSE,
    topic                   VARCHAR(100),
    difficulty              VARCHAR(30),
    explanation             TEXT,
    is_bank_question        BOOLEAN       NOT NULL DEFAULT FALSE,
    origin                  VARCHAR(30)   NOT NULL DEFAULT 'MANUAL',
    tags                    TEXT,
    version                 INTEGER       NOT NULL DEFAULT 1,
    parent_question_id      INTEGER,
    is_latest               BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMP     NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMP     NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_questions_course
        FOREIGN KEY (course_id)
        REFERENCES courses(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_questions_created_by
        FOREIGN KEY (created_by)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT fk_questions_parent
        FOREIGN KEY (parent_question_id)
        REFERENCES questions(id)
        ON DELETE SET NULL,

    CONSTRAINT chk_question_type
        CHECK (question_type IN ('MULTIPLE_CHOICE', 'MULTIPLE_SELECT', 'TRUE_FALSE', 'NUMERICAL', 'DESCRIPTIVE', 'SHORT_ANSWER'))
);

-- Ordered mapping between Quizzes and Questions (FR-I19)
CREATE TABLE quiz_questions (
    id             SERIAL PRIMARY KEY,
    quiz_id        INTEGER       NOT NULL,
    question_id    INTEGER       NOT NULL,
    order_index    INTEGER       NOT NULL DEFAULT 1,
    marks          NUMERIC(8,2),
    negative_marks NUMERIC(8,2),
    is_required    BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMP     NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_quiz_questions_quiz
        FOREIGN KEY (quiz_id)
        REFERENCES quizzes(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_quiz_questions_question
        FOREIGN KEY (question_id)
        REFERENCES questions(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_quiz_questions_quiz_question
        UNIQUE (quiz_id, question_id)
);

-- Persistent server-side quiz attempt tracking for FR-I20 / DR-ED06 / S19, S22, S24
CREATE TABLE quiz_attempts (
    id             SERIAL PRIMARY KEY,
    quiz_id        INTEGER      NOT NULL,
    student_id     INTEGER      NOT NULL,
    attempt_number INTEGER      NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'IN_PROGRESS',
    started_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    expires_at     TIMESTAMP,
    submitted_at   TIMESTAMP,
    obtained_marks NUMERIC(8,2),
    created_at     TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP    NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_quiz_attempts_quiz
        FOREIGN KEY (quiz_id)
        REFERENCES quizzes(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_quiz_attempts_student
        FOREIGN KEY (student_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_quiz_attempts_quiz_student_num
        UNIQUE (quiz_id, student_id, attempt_number),

    CONSTRAINT chk_quiz_attempt_status
        CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'EXPIRED')),

    CONSTRAINT chk_quiz_attempt_number
        CHECK (attempt_number >= 1)
);

-- FR-I22: Persistent evaluated answers and marking records for quiz attempts
CREATE TABLE quiz_attempt_answers (
    id                SERIAL PRIMARY KEY,
    attempt_id        INTEGER       NOT NULL,
    question_id       INTEGER       NOT NULL,
    submitted_answer  TEXT,
    awarded_marks     NUMERIC(8,2)  NOT NULL DEFAULT 0.00,
    max_marks         NUMERIC(8,2)  NOT NULL DEFAULT 0.00,
    evaluation_status VARCHAR(30)   NOT NULL DEFAULT 'UNANSWERED',
    feedback          TEXT,
    evaluated_at      TIMESTAMP,
    created_at        TIMESTAMP     NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP     NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_quiz_attempt_answers_attempt
        FOREIGN KEY (attempt_id)
        REFERENCES quiz_attempts(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_quiz_attempt_answers_question
        FOREIGN KEY (question_id)
        REFERENCES questions(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_quiz_attempt_answers_attempt_question
        UNIQUE (attempt_id, question_id),

    CONSTRAINT chk_attempt_answer_status
        CHECK (evaluation_status IN ('CORRECT', 'INCORRECT', 'PARTIALLY_CORRECT', 'MANUAL_GRADING_REQUIRED', 'PENDING', 'UNANSWERED', 'INVALID_SUBMISSION'))
);
-- Step 13 / FR-I13: Chunked and Resumable Video Uploads
CREATE TABLE IF NOT EXISTS video_uploads (
    id VARCHAR(64) PRIMARY KEY,
    lesson_id INT NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    uploader_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    filename VARCHAR(255) NOT NULL,
    file_type VARCHAR(100) NOT NULL,
    total_bytes BIGINT NOT NULL,
    received_bytes BIGINT NOT NULL DEFAULT 0,
    chunk_size BIGINT NOT NULL,
    total_chunks INT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'INITIATED',
    storage_path VARCHAR(500),
    hls_url VARCHAR(500),
    dash_url VARCHAR(500),
    failure_reason TEXT,
    expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- FR-I10: Course Pricing, Discounts and Enrollment Limits
ALTER TABLE courses ADD COLUMN IF NOT EXISTS price NUMERIC(10, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS discount_type VARCHAR(20);
ALTER TABLE courses ADD COLUMN IF NOT EXISTS discount_value NUMERIC(10, 2) DEFAULT 0.00;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS discount_start_date TIMESTAMP;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS discount_end_date TIMESTAMP;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS enrollment_limit INTEGER;

-- Step 34 / FR-I08: Course Submission History
CREATE TABLE IF NOT EXISTS course_submissions (
    id SERIAL PRIMARY KEY,
    course_id INT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    instructor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING_REVIEW',
    comments TEXT,
    snapshot_data TEXT,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);




-- STUDENT QUIZ SUBSYSTEM ADDITIONS (FR-S18 to FR-S26)

-- Ensure quiz_attempts has grading and pass/fail summary columns
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS total_marks INT DEFAULT 0;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS percentage DECIMAL(5,2) DEFAULT 0.00;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS is_passed BOOLEAN DEFAULT FALSE;

-- Student Selected Answers / Autosave Table (FR-S21, FR-S24)
CREATE TABLE IF NOT EXISTS quiz_attempt_answers (
    id SERIAL PRIMARY KEY,
    attempt_id INT NOT NULL REFERENCES quiz_attempts(id) ON DELETE CASCADE,
    question_id INT NOT NULL REFERENCES questions(id) ON DELETE CASCADE,
    selected_answer TEXT,
    is_correct BOOLEAN DEFAULT FALSE,
    marks_awarded INT DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_attempt_question UNIQUE (attempt_id, question_id)
);

-- =========================
-- Step 5 / FR-I70: Notification Centre
-- =========================
CREATE TABLE IF NOT EXISTS notifications (
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type        VARCHAR(50)  NOT NULL DEFAULT 'SYSTEM',
    title       VARCHAR(255),
    message     TEXT         NOT NULL,
    link        VARCHAR(500),
    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at     TIMESTAMP,
    created_at  TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- =========================
-- Step 12 / FR-I39: Course Announcements
-- =========================
CREATE TABLE IF NOT EXISTS course_announcements (
    id            SERIAL PRIMARY KEY,
    course_id     INTEGER      NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    instructor_id INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title         VARCHAR(255) NOT NULL,
    content       TEXT         NOT NULL,
    is_pinned     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- Step 35 / FR-I71: Course Review Status and Resubmit
ALTER TABLE courses DROP CONSTRAINT IF EXISTS chk_courses_status;
ALTER TABLE courses ADD CONSTRAINT chk_courses_status CHECK (status IN ('draft', 'pending_review', 'published', 'archived', 'rejected', 'changes_requested', 'unpublished'));
ALTER TABLE courses ADD COLUMN IF NOT EXISTS review_comments TEXT;

ALTER TABLE course_submissions ADD COLUMN IF NOT EXISTS review_comments TEXT;
ALTER TABLE course_submissions ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP;

-- Step 36 / FR-I09: Edit and Unpublish Course Audits
CREATE TABLE IF NOT EXISTS course_audits (
    id SERIAL PRIMARY KEY,
    course_id INT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    actor_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    action_type VARCHAR(50) NOT NULL,
    changed_fields TEXT,
    previous_values TEXT,
    new_values TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Step 37 / FR-I12: Course Archiving, Soft Deletion, and Certificates
ALTER TABLE courses ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

CREATE TABLE IF NOT EXISTS certificates (
    id SERIAL PRIMARY KEY,
    course_id INT NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    student_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    certificate_code VARCHAR(100) UNIQUE,
    issued_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Step 44 / FR-I56: Certificate Completion Criteria and Rules (DR-03)
CREATE TABLE IF NOT EXISTS course_completion_criteria (
    id SERIAL PRIMARY KEY,
    course_id INT NOT NULL UNIQUE REFERENCES courses(id) ON DELETE CASCADE,
    min_lesson_completion_percentage NUMERIC(5, 2) NOT NULL DEFAULT 100.00,
    min_quiz_passing_marks NUMERIC(8, 2),
    min_quiz_passing_percentage NUMERIC(5, 2),
    require_all_quizzes_passed BOOLEAN NOT NULL DEFAULT FALSE,
    mandatory_lesson_ids TEXT,
    mandatory_quiz_ids TEXT,
    is_locked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS lesson_progress (
    id SERIAL PRIMARY KEY,
    student_id INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lesson_id INT NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    completed_at TIMESTAMP NOT NULL DEFAULT NOW(),
    is_completed BOOLEAN NOT NULL DEFAULT TRUE,
    UNIQUE (student_id, lesson_id)
);

-- Step 46 / FR-I30: Descriptive Submissions Grading & Grader Attribution
ALTER TABLE quiz_attempt_answers ADD COLUMN IF NOT EXISTS grader_id INTEGER REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE quiz_attempt_answers DROP CONSTRAINT IF EXISTS chk_attempt_answer_status;
ALTER TABLE quiz_attempt_answers ADD CONSTRAINT chk_attempt_answer_status
    CHECK (evaluation_status IN ('CORRECT', 'INCORRECT', 'PARTIALLY_CORRECT', 'MANUAL_GRADING_REQUIRED', 'EVALUATED_UNPUBLISHED', 'PUBLISHED', 'PENDING', 'UNANSWERED', 'INVALID_SUBMISSION'));
-- Step 19 / FR-I16: Content Reorder, Replace and Remove
ALTER TABLE lecture_materials ADD COLUMN IF NOT EXISTS order_index INTEGER NOT NULL DEFAULT 1;
ALTER TABLE lecture_materials ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

-- Step 20 / FR-I18: Scheduled Content Release
ALTER TABLE lecture_materials ADD COLUMN IF NOT EXISTS release_at TIMESTAMP;
ALTER TABLE lecture_materials ADD COLUMN IF NOT EXISTS is_released BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE lecture_materials ADD COLUMN IF NOT EXISTS time_zone VARCHAR(50) DEFAULT 'Asia/Kolkata';

ALTER TABLE lessons ADD COLUMN IF NOT EXISTS release_at TIMESTAMP;
ALTER TABLE lessons ADD COLUMN IF NOT EXISTS is_released BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE lessons ADD COLUMN IF NOT EXISTS time_zone VARCHAR(50) DEFAULT 'Asia/Kolkata';

-- Step 47 / FR-I31 & FR-I23: Feedback on Graded Work & Visibility Settings
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS feedback_released BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS overall_feedback TEXT;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS grader_id INTEGER REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS feedback_at TIMESTAMP;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS is_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE quiz_attempt_answers ADD COLUMN IF NOT EXISTS feedback_at TIMESTAMP;

-- Step 48 / FR-I32: Override Grades with Justification & Result Versioning (DR-01, DR-ED04)
CREATE TABLE IF NOT EXISTS grading_result_versions (
    id SERIAL PRIMARY KEY,
    attempt_id INTEGER NOT NULL REFERENCES quiz_attempts(id) ON DELETE CASCADE,
    answer_id INTEGER REFERENCES quiz_attempt_answers(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL DEFAULT 1,
    previous_marks NUMERIC(8,2) NOT NULL,
    new_marks NUMERIC(8,2) NOT NULL,
    max_marks NUMERIC(8,2) NOT NULL,
    justification TEXT NOT NULL,
    instructor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    status_before VARCHAR(30),
    status_after VARCHAR(30),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

ALTER TABLE quiz_attempt_answers ADD COLUMN IF NOT EXISTS is_overridden BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS is_overridden BOOLEAN NOT NULL DEFAULT FALSE;

-- Step 25 / FR-I65: Marking Rules (Negative, Partial, Tolerance)
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS negative_marking BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS partial_marking BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS numeric_tolerance NUMERIC(8,2) DEFAULT 0.00;

-- Step 26 / FR-I24: Question Bank & Versioning
ALTER TABLE questions ADD COLUMN IF NOT EXISTS origin VARCHAR(30) NOT NULL DEFAULT 'MANUAL';
ALTER TABLE questions ADD COLUMN IF NOT EXISTS tags TEXT;
ALTER TABLE questions ADD COLUMN IF NOT EXISTS version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE questions ADD COLUMN IF NOT EXISTS parent_question_id INTEGER REFERENCES questions(id) ON DELETE SET NULL;
ALTER TABLE questions ADD COLUMN IF NOT EXISTS is_latest BOOLEAN NOT NULL DEFAULT TRUE;

-- Step 27 / FR-I23: Answer Review and Feedback Toggle
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS show_correct_answers BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS show_feedback BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS answer_release_timing VARCHAR(30) NOT NULL DEFAULT 'IMMEDIATELY';
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS is_exam BOOLEAN NOT NULL DEFAULT FALSE;

-- Step 28 / FR-I68: Assignments & Submissions
CREATE TABLE IF NOT EXISTS assignments (
    id SERIAL PRIMARY KEY,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    module_id INTEGER REFERENCES course_modules(id) ON DELETE SET NULL,
    lesson_id INTEGER REFERENCES lessons(id) ON DELETE SET NULL,
    created_by INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    instructions TEXT,
    deadline TIMESTAMP NOT NULL,
    max_marks NUMERIC(8, 2) NOT NULL DEFAULT 100.00,
    rubric TEXT,
    submission_type VARCHAR(50) NOT NULL DEFAULT 'FILE',
    late_policy VARCHAR(50) NOT NULL DEFAULT 'REJECT',
    late_penalty_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'PUBLISHED',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS assignment_submissions (
    id SERIAL PRIMARY KEY,
    assignment_id INTEGER NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    submission_type VARCHAR(50) NOT NULL DEFAULT 'FILE',
    file_url VARCHAR(500),
    file_name VARCHAR(255),
    file_size_bytes BIGINT,
    text_content TEXT,
    submitted_at TIMESTAMP NOT NULL DEFAULT NOW(),
    is_late BOOLEAN NOT NULL DEFAULT FALSE,
    applied_penalty_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    grading_status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    awarded_marks NUMERIC(8, 2),
    feedback TEXT,
    grader_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
    graded_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_assignment_student UNIQUE (assignment_id, student_id)
);

-- Step 38 / FR-I25: Create and Schedule Examinations
CREATE TABLE IF NOT EXISTS exams (
    id SERIAL PRIMARY KEY,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    created_by INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    description TEXT,
    instructions TEXT,
    start_window TIMESTAMP NOT NULL,
    end_window TIMESTAMP NOT NULL,
    duration_minutes INTEGER NOT NULL,
    time_zone VARCHAR(50) NOT NULL DEFAULT 'UTC',
    max_marks NUMERIC(8, 2) NOT NULL DEFAULT 100.00,
    passing_marks NUMERIC(8, 2),
    max_attempts INTEGER NOT NULL DEFAULT 1,
    min_progress_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    require_prerequisites BOOLEAN NOT NULL DEFAULT TRUE,
    require_enrollment BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS exam_questions (
    id SERIAL PRIMARY KEY,
    exam_id INTEGER NOT NULL REFERENCES exams(id) ON DELETE CASCADE,
    question_id INTEGER NOT NULL REFERENCES questions(id) ON DELETE RESTRICT,
    version INTEGER NOT NULL DEFAULT 1,
    marks NUMERIC(8, 2) NOT NULL DEFAULT 1.00,
    order_index INTEGER NOT NULL DEFAULT 1,
    CONSTRAINT uq_exam_question_order UNIQUE (exam_id, order_index)
);

CREATE TABLE IF NOT EXISTS exam_attempts (
    id SERIAL PRIMARY KEY,
    exam_id INTEGER NOT NULL REFERENCES exams(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    attempt_number INTEGER NOT NULL DEFAULT 1,
    started_at TIMESTAMP NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMP NOT NULL,
    submitted_at TIMESTAMP,
    status VARCHAR(30) NOT NULL DEFAULT 'IN_PROGRESS',
    total_marks NUMERIC(8, 2),
    obtained_marks NUMERIC(8, 2),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_exam_student_attempt UNIQUE (exam_id, student_id, attempt_number)
);

-- Step 39 / FR-I27: Randomised Exam Sets
ALTER TABLE exams ADD COLUMN IF NOT EXISTS is_randomized BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE exams ADD COLUMN IF NOT EXISTS random_seed BIGINT;
ALTER TABLE exams ADD COLUMN IF NOT EXISTS total_sets INTEGER NOT NULL DEFAULT 1;

ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS set_label VARCHAR(50);
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS random_seed BIGINT;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS question_order TEXT;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS option_shuffle_map TEXT;

CREATE TABLE IF NOT EXISTS exam_blueprints (
    id SERIAL PRIMARY KEY,
    exam_id INTEGER NOT NULL REFERENCES exams(id) ON DELETE CASCADE,
    topic VARCHAR(100),
    difficulty VARCHAR(30),
    question_count INTEGER NOT NULL DEFAULT 1,
    marks_per_question NUMERIC(8, 2) NOT NULL DEFAULT 1.00,
    order_index INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Step 40 / FR-I26: Examination Monitoring Rules
CREATE TABLE IF NOT EXISTS exam_monitoring_configs (
    id SERIAL PRIMARY KEY,
    exam_id INTEGER NOT NULL REFERENCES exams(id) ON DELETE CASCADE,
    tab_switch_detection BOOLEAN NOT NULL DEFAULT TRUE,
    tab_switch_limit INTEGER NOT NULL DEFAULT 3,
    require_fullscreen BOOLEAN NOT NULL DEFAULT TRUE,
    fullscreen_exit_limit INTEGER NOT NULL DEFAULT 2,
    require_screen_share BOOLEAN NOT NULL DEFAULT FALSE,
    require_webcam BOOLEAN NOT NULL DEFAULT FALSE,
    require_microphone BOOLEAN NOT NULL DEFAULT FALSE,
    require_student_consent BOOLEAN NOT NULL DEFAULT TRUE,
    unsupported_browser_policy VARCHAR(30) NOT NULL DEFAULT 'WARN',
    consent_text TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_exam_monitoring_exam UNIQUE (exam_id)
);

ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS consent_given BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS consent_given_at TIMESTAMP;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS tab_switch_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS fullscreen_exit_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS monitoring_flags TEXT;

-- Step 41 / FR-I66: Question Correction Policy
ALTER TABLE exams ADD COLUMN IF NOT EXISTS question_correction_policy VARCHAR(30) NOT NULL DEFAULT 'AWARD_FULL_MARKS';

-- Step 49 / FR-I74: Result Change History
CREATE TABLE IF NOT EXISTS result_versions (
    id SERIAL PRIMARY KEY,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    assessment_type VARCHAR(30) NOT NULL,
    assessment_id INTEGER NOT NULL,
    assessment_title VARCHAR(255),
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    attempt_id INTEGER,
    old_score NUMERIC(8, 2),
    new_score NUMERIC(8, 2),
    old_value VARCHAR(255) NOT NULL,
    new_value VARCHAR(255) NOT NULL,
    reason TEXT NOT NULL,
    actor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- Step 50 / FR-I33: Pending Grading Alerts
CREATE TABLE IF NOT EXISTS pending_grading_alerts (
    id SERIAL PRIMARY KEY,
    instructor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    alert_type VARCHAR(30) NOT NULL,
    pending_count INTEGER NOT NULL DEFAULT 0,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    sent_at TIMESTAMP NOT NULL DEFAULT NOW(),
    digest_date DATE,
    CONSTRAINT uq_grading_alert_digest UNIQUE (instructor_id, course_id, alert_type, digest_date)
);

-- =====================================================

-- STUDENT BACKEND: FR-S52 TO FR-S79
-- ============================================================

-- FR-S52: Personalized Study Schedule (Section 8)
CREATE TABLE IF NOT EXISTS study_schedules (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id INTEGER REFERENCES courses(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    task_description TEXT,
    item_type VARCHAR(50) NOT NULL DEFAULT 'REVISION',
    reference_id INTEGER,
    scheduled_start TIMESTAMP NOT NULL,
    scheduled_end TIMESTAMP NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP,
    time_zone VARCHAR(50) NOT NULL DEFAULT 'UTC',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- FR-S52 to FR-S61: Examination Monitoring and Anti-Cheating (Section 9)
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS screen_share_consent_given BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS screen_share_consent_at TIMESTAMP;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS screen_share_active BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS exam_monitoring_logs (
    id SERIAL PRIMARY KEY,
    attempt_id INTEGER NOT NULL REFERENCES exam_attempts(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    exam_id INTEGER NOT NULL REFERENCES exams(id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    event_timestamp TIMESTAMP NOT NULL DEFAULT NOW(),
    duration_seconds INTEGER DEFAULT 0,
    details TEXT,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    rule_triggered VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- FR-S62 to FR-S65: Communication and Interaction (Section 10)
CREATE TABLE IF NOT EXISTS course_announcements (
    id SERIAL PRIMARY KEY,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    instructor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS course_discussions (
    id SERIAL PRIMARY KEY,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    lecture_id INTEGER REFERENCES lectures(id) ON DELETE SET NULL,
    is_answered BOOLEAN NOT NULL DEFAULT FALSE,
    upvotes INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS discussion_replies (
    id SERIAL PRIMARY KEY,
    discussion_id INTEGER NOT NULL REFERENCES course_discussions(id) ON DELETE CASCADE,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    is_instructor_reply BOOLEAN NOT NULL DEFAULT FALSE,
    is_accepted_answer BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS student_notifications (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id INTEGER REFERENCES courses(id) ON DELETE CASCADE,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(255) NOT NULL,
    message TEXT NOT NULL,
    reference_id INTEGER,
    reference_url VARCHAR(255),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- FR-S66 to FR-S70: Gamification and Engagement (Section 11)
CREATE TABLE IF NOT EXISTS student_gamification (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    total_points INTEGER NOT NULL DEFAULT 0,
    current_streak_days INTEGER NOT NULL DEFAULT 0,
    longest_streak_days INTEGER NOT NULL DEFAULT 0,
    last_activity_date DATE,
    level INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS gamification_point_logs (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    activity_type VARCHAR(50) NOT NULL,
    points_awarded INTEGER NOT NULL,
    reference_id INTEGER,
    description VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS badges (
    id SERIAL PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    icon_url VARCHAR(255),
    points_required INTEGER NOT NULL DEFAULT 0,
    category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS student_badges (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    badge_id INTEGER NOT NULL REFERENCES badges(id) ON DELETE CASCADE,
    awarded_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_student_badge UNIQUE (student_id, badge_id)
);

CREATE TABLE IF NOT EXISTS learning_challenges (
    id SERIAL PRIMARY KEY,
    course_id INTEGER REFERENCES courses(id) ON DELETE CASCADE,
    title VARCHAR(255) NOT NULL,
    description TEXT,
    points_reward INTEGER NOT NULL DEFAULT 50,
    target_type VARCHAR(50) NOT NULL,
    target_count INTEGER NOT NULL DEFAULT 5,
    start_date TIMESTAMP NOT NULL,
    end_date TIMESTAMP NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS student_challenge_progress (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    challenge_id INTEGER NOT NULL REFERENCES learning_challenges(id) ON DELETE CASCADE,
    current_progress INTEGER NOT NULL DEFAULT 0,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at TIMESTAMP,
    CONSTRAINT uq_student_challenge UNIQUE (student_id, challenge_id)
);

-- FR-S71 to FR-S76: AI-Based Learning Assistance (Section 12)
CREATE TABLE IF NOT EXISTS ai_learning_queries (
    id SERIAL PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    query_type VARCHAR(50) NOT NULL,
    context_type VARCHAR(50),
    context_id INTEGER,
    prompt_text TEXT NOT NULL,
    response_text TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);


-- Step 51 / FR-I34: Publish or Withhold Results
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS results_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS results_published_at TIMESTAMP;
ALTER TABLE quizzes ADD COLUMN IF NOT EXISTS results_withheld BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE assignments ADD COLUMN IF NOT EXISTS results_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE assignments ADD COLUMN IF NOT EXISTS results_published_at TIMESTAMP;
ALTER TABLE assignments ADD COLUMN IF NOT EXISTS results_withheld BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE exams ADD COLUMN IF NOT EXISTS results_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE exams ADD COLUMN IF NOT EXISTS results_published_at TIMESTAMP;
ALTER TABLE exams ADD COLUMN IF NOT EXISTS results_withheld BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS is_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS published_at TIMESTAMP;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS is_locked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE assignment_submissions ADD COLUMN IF NOT EXISTS is_published BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE assignment_submissions ADD COLUMN IF NOT EXISTS published_at TIMESTAMP;
ALTER TABLE assignment_submissions ADD COLUMN IF NOT EXISTS is_locked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS published_at TIMESTAMP;
ALTER TABLE quiz_attempts ADD COLUMN IF NOT EXISTS is_locked BOOLEAN NOT NULL DEFAULT FALSE;

-- Step 56 / FR-I69: Flag and Escalate Attempts
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS review_status VARCHAR(30) NOT NULL DEFAULT 'NONE';
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS review_notes TEXT;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS reviewed_by INTEGER REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS escalated_at TIMESTAMP;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS escalation_reason TEXT;
ALTER TABLE exam_attempts ADD COLUMN IF NOT EXISTS escalation_recommendation VARCHAR(100);

CREATE TABLE IF NOT EXISTS exam_attempt_review_history (
    id SERIAL PRIMARY KEY,
    attempt_id INTEGER NOT NULL REFERENCES exam_attempts(id) ON DELETE CASCADE,
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    action VARCHAR(50) NOT NULL,
    notes TEXT,
    recommendation VARCHAR(100),
    reviewed_by INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Step 52 / FR-I35 & Step 53 / FR-I36: Reported Questions
CREATE TABLE IF NOT EXISTS reported_questions (
    id SERIAL PRIMARY KEY,
    assessment_type VARCHAR(20) NOT NULL,
    assessment_id INTEGER NOT NULL,
    question_id INTEGER NOT NULL,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    report_count INTEGER NOT NULL DEFAULT 1,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    latest_reason VARCHAR(255),
    latest_explanation TEXT,
    first_reported_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_reported_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    escalate_at TIMESTAMP,
    escalated_to_admin BOOLEAN NOT NULL DEFAULT FALSE,
    escalated_at TIMESTAMP,
    resolution_action VARCHAR(50),
    resolution_comment TEXT,
    resolved_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
    resolved_at TIMESTAMP,
    correction_applied BOOLEAN NOT NULL DEFAULT FALSE,
    correction_applied_at TIMESTAMP,
    correction_applied_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
    correction_policy VARCHAR(50),
    affected_attempts_count INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reported_question_assessment UNIQUE (assessment_type, assessment_id, question_id)
);

CREATE TABLE IF NOT EXISTS student_question_reports (
    id SERIAL PRIMARY KEY,
    reported_question_id INTEGER NOT NULL REFERENCES reported_questions(id) ON DELETE CASCADE,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    attempt_id INTEGER,
    reason VARCHAR(255) NOT NULL,
    explanation TEXT,
    reported_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_student_question_report UNIQUE (reported_question_id, student_id)
);

-- Step 55 / FR-I29: Examination Monitoring Logs
CREATE TABLE IF NOT EXISTS exam_monitoring_events (
    id SERIAL PRIMARY KEY,
    attempt_id INTEGER NOT NULL REFERENCES exam_attempts(id) ON DELETE CASCADE,
    event_type VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'LOW',
    event_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    duration_seconds INTEGER,
    metadata_json TEXT,
    notes VARCHAR(255)
);

-- Step 56: Examination Attempt Answers
CREATE TABLE IF NOT EXISTS exam_attempt_answers (
    id SERIAL PRIMARY KEY,
    attempt_id INTEGER NOT NULL REFERENCES exam_attempts(id) ON DELETE CASCADE,
    question_id INTEGER NOT NULL REFERENCES questions(id),
    answer_text TEXT,
    marks_awarded NUMERIC(8,2),
    feedback TEXT,
    saved_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_exam_attempt_answer UNIQUE (attempt_id, question_id)
);

-- Step 57 / FR-A31 (ADM-015): Admin Action Audit Logs
CREATE TABLE IF NOT EXISTS admin_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    action VARCHAR(100) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id VARCHAR(100) NOT NULL,
    target_name VARCHAR(255),
    details TEXT,
    previous_state TEXT,
    new_state TEXT,
    ip_address VARCHAR(45),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Step 58: AI Lecture Notes Documents & Synthesis Engine
CREATE TABLE IF NOT EXISTS lecture_notes_documents (
    id SERIAL PRIMARY KEY,
    lesson_id INTEGER NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    uploader_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    file_name VARCHAR(255) NOT NULL,
    file_type VARCHAR(100) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    storage_path VARCHAR(500) NOT NULL,
    extracted_text TEXT,
    text_extraction_status VARCHAR(30) NOT NULL DEFAULT 'COMPLETED',
    page_count INTEGER,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ai_lecture_syntheses (
    id SERIAL PRIMARY KEY,
    lesson_id INTEGER NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    notes_document_id INTEGER REFERENCES lecture_notes_documents(id) ON DELETE SET NULL,
    instructor_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    model_provider VARCHAR(50) NOT NULL,
    model_version VARCHAR(50) NOT NULL,
    prompt_tokens_used INTEGER,
    completion_tokens_used INTEGER,
    execution_time_ms INTEGER,
    executive_summary TEXT NOT NULL,
    full_study_guide_markdown TEXT NOT NULL,
    glossary_json TEXT,
    spoken_nuances_json TEXT,
    quiz_questions_json TEXT,
    flashcards_json TEXT,
    review_status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    reviewed_at TIMESTAMP,
    published_to_students BOOLEAN NOT NULL DEFAULT FALSE,
    published_at TIMESTAMP,
    instructor_notes TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- =========================
-- TABLE: two_factor_tokens (FR-A06, FR-I04)
-- =========================
CREATE TABLE IF NOT EXISTS two_factor_tokens (
    id                       BIGSERIAL PRIMARY KEY,
    user_id                  INTEGER NOT NULL,
    otp_code                 VARCHAR(6) NOT NULL,
    created_at               TIMESTAMP NOT NULL DEFAULT NOW(),
    expires_at               TIMESTAMP NOT NULL,
    is_used                  BOOLEAN NOT NULL DEFAULT FALSE,
    attempt_count            INTEGER NOT NULL DEFAULT 0,
    purpose                  VARCHAR(50) NOT NULL DEFAULT 'PASSWORD_RESET',
    CONSTRAINT two_factor_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- =========================
-- TABLE: student_study_sessions (FR-S52)
-- =========================
CREATE TABLE IF NOT EXISTS student_study_sessions (
    id INTEGER GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    student_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    course_id INTEGER NOT NULL REFERENCES courses(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    notes TEXT,
    starts_at_utc TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    ends_at_utc TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT (NOW() AT TIME ZONE 'UTC'),
    updated_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT (NOW() AT TIME ZONE 'UTC'),
    CONSTRAINT ck_student_study_sessions_order CHECK (ends_at_utc > starts_at_utc)
);

-- FR-A04 (ADM-027): Admin & Sub-Admin Role Assignments with Permission Sets
CREATE TABLE IF NOT EXISTS admin_role_assignments (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    admin_role VARCHAR(30) NOT NULL,
    permissions TEXT NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_by INTEGER REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Adaptive AI Quiz Schema & Indexes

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
        -- Only allow marking an ISSUED statement as SUPERSEDED (status & is_latest); all financial fields are immutable.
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
-- ADM-027 / FR-A04: Granular Admin & Sub-Admin Permissions
-- =========================
CREATE TABLE IF NOT EXISTS user_admin_permissions (
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER     NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    permission  VARCHAR(80) NOT NULL,
    granted_by  INTEGER     REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMP   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_admin_permission UNIQUE (user_id, permission)
);

-- =========================
-- ADM-032 / ADM-034 / ADM-048: Platform Settings, Privacy Compliance & Integrations
-- =========================
CREATE TABLE IF NOT EXISTS platform_settings (
    id            SERIAL PRIMARY KEY,
    setting_key   VARCHAR(100) NOT NULL UNIQUE,
    setting_value TEXT         NOT NULL,
    category      VARCHAR(50)  NOT NULL DEFAULT 'GENERAL',
    description   VARCHAR(255),
    updated_by    INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    updated_at    TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS integration_configs (
    id                SERIAL PRIMARY KEY,
    integration_type  VARCHAR(50)  NOT NULL UNIQUE,
    provider_name     VARCHAR(100) NOT NULL,
    enabled           BOOLEAN      NOT NULL DEFAULT TRUE,
    endpoint_url      VARCHAR(500),
    config_json       TEXT,
    masked_api_key    VARCHAR(100),
    status            VARCHAR(30)  NOT NULL DEFAULT 'CONFIGURED',
    last_checked_at   TIMESTAMP,
    updated_by        INTEGER      REFERENCES users(id) ON DELETE SET NULL,
    updated_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

-- =========================
-- ADM-031 / ADM-030: Notification Templates & Broadcast Announcements
-- =========================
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

-- =========================
-- ADM-035..038 (FR-A11..FR-A14): Content Moderation Reports & Queue
-- =========================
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

-- Issue #313: AI Token Usage Quotas, Cost Guardrails & BYOK (Bring Your Own Key)
CREATE TABLE IF NOT EXISTS ai_token_usage (
    id                BIGSERIAL PRIMARY KEY,
    user_id           INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    feature           VARCHAR(50)  NOT NULL,
    provider          VARCHAR(50)  NOT NULL,
    prompt_tokens     INTEGER      NOT NULL DEFAULT 0,
    completion_tokens INTEGER      NOT NULL DEFAULT 0,
    used_byok         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS ai_user_api_keys (
    id                SERIAL PRIMARY KEY,
    user_id           INTEGER      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider          VARCHAR(50)  NOT NULL,
    encrypted_api_key TEXT         NOT NULL,
    key_last_four     VARCHAR(8)   NOT NULL,
    updated_at        TIMESTAMP    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_user_api_key UNIQUE (user_id, provider)
);

CREATE TABLE IF NOT EXISTS ai_user_quota_overrides (
    user_id           INTEGER   PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    daily_token_limit BIGINT    NOT NULL,
    updated_by        INTEGER   REFERENCES users(id) ON DELETE SET NULL,
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW()
);
