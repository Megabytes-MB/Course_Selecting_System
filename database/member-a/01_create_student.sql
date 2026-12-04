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
