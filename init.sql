-- ================================================================
-- evalAI — Database Schema v3 (COMPLETE)
-- New: class_name, passing_marks, display_max_marks columns
-- New: class_report_cards table
-- ================================================================

CREATE DATABASE IF NOT EXISTS answer_evaluation_db
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE answer_evaluation_db;

-- ── Teachers / Users ──────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS users (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    full_name   VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_email (email)
);

-- ── Answer Sheet Submissions ──────────────────────────────────────
CREATE TABLE IF NOT EXISTS submissions (
    id                  INT AUTO_INCREMENT PRIMARY KEY,
    student_id          INT           NOT NULL,           -- teacher who uploaded
    student_name        VARCHAR(100)  DEFAULT 'Unknown Student',
    student_roll_id     VARCHAR(50)   DEFAULT NULL,
    class_name          VARCHAR(50)   DEFAULT NULL,       -- e.g. "CS-3A", "BCA-2B"
    question_id         VARCHAR(100)  DEFAULT 'General',  -- subject name
    file_name           VARCHAR(255)  NOT NULL,
    answer_pdf_path     VARCHAR(500)  DEFAULT NULL,
    question_pdf_path   VARCHAR(500)  DEFAULT NULL,
    upload_time         TIMESTAMP     DEFAULT CURRENT_TIMESTAMP,
    extracted_text      MEDIUMTEXT    DEFAULT NULL,
    score               INT           DEFAULT NULL,        -- obtained marks
    display_max_marks   INT           DEFAULT NULL,        -- denominator (attempted questions only)
    total_paper_marks   INT           DEFAULT NULL,        -- full paper max marks
    feedback            TEXT          DEFAULT NULL,
    pdf_page_count      INT           DEFAULT NULL,
    file_size_kb        INT           DEFAULT NULL,
    optional_rule       VARCHAR(200)  DEFAULT NULL,        -- e.g. "Attempt any 5 of 7"
    passing_marks       INT           DEFAULT 0,           -- 0 = not set
    is_pass             TINYINT(1)    DEFAULT NULL,        -- 1=pass, 0=fail, NULL=not evaluated
    FOREIGN KEY (student_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_teacher     (student_id),
    INDEX idx_class       (class_name),
    INDEX idx_upload_time (upload_time)
);

-- ── Question Groups (how teacher set up the paper) ─────────────────
CREATE TABLE IF NOT EXISTS question_groups (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    submission_id INT          NOT NULL,
    group_label   VARCHAR(100) DEFAULT NULL,
    from_q        INT          NOT NULL,
    to_q          INT          NOT NULL,
    marks_each    INT          NOT NULL,
    optional_rule VARCHAR(200) DEFAULT NULL,    -- per-group: "Attempt any 3 of 5"
    FOREIGN KEY (submission_id) REFERENCES submissions(id) ON DELETE CASCADE,
    INDEX idx_sub (submission_id)
);

-- ── Per-Question Evaluation Results ───────────────────────────────
CREATE TABLE IF NOT EXISTS question_results (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    submission_id    INT         NOT NULL,
    question_number  INT         NOT NULL,
    question_text    TEXT        DEFAULT NULL,
    student_answer   MEDIUMTEXT  DEFAULT NULL,  -- what student actually wrote
    marks_obtained   INT         DEFAULT 0,
    max_marks        INT         NOT NULL,
    feedback         TEXT        DEFAULT NULL,
    not_attempted    TINYINT(1)  DEFAULT 0,     -- 1 = student skipped this question
    FOREIGN KEY (submission_id) REFERENCES submissions(id) ON DELETE CASCADE,
    INDEX idx_sub (submission_id),
    INDEX idx_qno (question_number)
);    

ALTER TABLE submissions ADD COLUMN total_max_marks INT DEFAULT 0;
ALTER TABLE question_results ADD COLUMN question_label VARCHAR(100);



