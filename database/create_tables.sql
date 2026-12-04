-- Generated from the module scripts listed below; see database/run-order.md.

-- member-a/01_create_student.sql
CREATE TABLE student (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_no VARCHAR(20) NOT NULL,
    name VARCHAR(50) NOT NULL,
    major VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_student_no UNIQUE (student_no),
    CONSTRAINT ck_student_no CHECK (REGEXP_LIKE(student_no, '[^[:space:]]')),
    CONSTRAINT ck_student_name CHECK (REGEXP_LIKE(name, '[^[:space:]]')),
    CONSTRAINT ck_student_major CHECK (REGEXP_LIKE(major, '[^[:space:]]')),
    INDEX ix_student_major_no (major, student_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- member-b/02_create_teacher_course.sql
-- MySQL 8.4; caller selects an empty database. No cross-module tables are created here.
CREATE TABLE teacher (
    id BIGINT NOT NULL AUTO_INCREMENT,
    teacher_no VARCHAR(20) NOT NULL,
    name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_teacher_no UNIQUE (teacher_no),
    CONSTRAINT ck_teacher_no CHECK (REGEXP_LIKE(teacher_no, '[^[:space:]]')),
    CONSTRAINT ck_teacher_name CHECK (REGEXP_LIKE(name, '[^[:space:]]'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE course (
    id BIGINT NOT NULL AUTO_INCREMENT,
    course_code VARCHAR(20) NOT NULL,
    name VARCHAR(100) NOT NULL,
    credits DECIMAL(4,1) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_course_code UNIQUE (course_code),
    CONSTRAINT ck_course_code CHECK (REGEXP_LIKE(course_code, '[^[:space:]]')),
    CONSTRAINT ck_course_name CHECK (REGEXP_LIKE(name, '[^[:space:]]')),
    CONSTRAINT ck_course_credits CHECK (credits > 0),
    INDEX ix_course_credits_code (credits DESC, course_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- member-c/03_create_semester_teaching.sql
CREATE TABLE semester (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_semester_name UNIQUE (name),
    CONSTRAINT ck_semester_name CHECK (REGEXP_LIKE(name, '[^[:space:]]')),
    CONSTRAINT ck_semester_dates CHECK (end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE teaching_class (
    id BIGINT NOT NULL AUTO_INCREMENT,
    class_code VARCHAR(30) NOT NULL,
    course_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    semester_id BIGINT NOT NULL,
    capacity INT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_teaching_class_code UNIQUE (class_code),
    CONSTRAINT ck_teaching_class_code CHECK (REGEXP_LIKE(class_code, '[^[:space:]]')),
    CONSTRAINT ck_teaching_class_capacity CHECK (capacity > 0),
    CONSTRAINT fk_teaching_class_course FOREIGN KEY (course_id)
        REFERENCES course (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_teaching_class_teacher FOREIGN KEY (teacher_id)
        REFERENCES teacher (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_teaching_class_semester FOREIGN KEY (semester_id)
        REFERENCES semester (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    INDEX ix_teaching_class_semester_course (semester_id, course_id),
    INDEX ix_teaching_class_teacher (teacher_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- member-a/04_create_enrollment.sql
CREATE TABLE enrollment (
    id BIGINT NOT NULL AUTO_INCREMENT,
    student_id BIGINT NOT NULL,
    teaching_class_id BIGINT NOT NULL,
    status VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL DEFAULT 'ENROLLED',
    selected_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    withdrawn_at DATETIME(6) NULL,
    score DECIMAL(5,2) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_enrollment_student_class UNIQUE (student_id, teaching_class_id),
    CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id) REFERENCES student(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_enrollment_class FOREIGN KEY (teaching_class_id) REFERENCES teaching_class(id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT ck_enrollment_status CHECK ((status = 'ENROLLED' AND CHAR_LENGTH(status) = 8) OR (status = 'WITHDRAWN' AND CHAR_LENGTH(status) = 9)),
    CONSTRAINT ck_enrollment_score CHECK (score IS NULL OR score BETWEEN 0 AND 100),
    CONSTRAINT ck_enrollment_state CHECK (
        (status = 'ENROLLED' AND withdrawn_at IS NULL) OR
        (status = 'WITHDRAWN' AND score IS NULL AND withdrawn_at IS NOT NULL AND withdrawn_at >= selected_at)
    ),
    INDEX ix_enrollment_class_status (teaching_class_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
