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
