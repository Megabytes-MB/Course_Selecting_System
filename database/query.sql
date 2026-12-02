-- Generated from the module scripts listed below; see database/run-order.md.

-- member-a/queries.sql
-- Q-A1 单表条件查询：种子数据预期1001、1002、1007、1010。
SELECT id, student_no, name, major FROM student
WHERE major = '计算机科学与技术' ORDER BY student_no;

-- Q-A2 INNER JOIN：种子数据学生1001两条，包含未出成绩记录。
SELECT s.student_no, s.name, tc.class_code, c.name AS course_name,
       e.status, e.score, e.selected_at
FROM student s INNER JOIN enrollment e ON e.student_id = s.id
INNER JOIN teaching_class tc ON tc.id = e.teaching_class_id
INNER JOIN course c ON c.id = tc.course_id
WHERE s.id = 1001 AND e.status = 'ENROLLED'
ORDER BY tc.class_code;

-- Q-A3 嵌套查询：没有有效选课的学生，包括只有退课记录者。预期1008、1010。
SELECT s.id, s.student_no, s.name FROM student s
WHERE NOT EXISTS (
    SELECT 1 FROM enrollment e WHERE e.student_id = s.id AND e.status = 'ENROLLED'
) ORDER BY s.student_no;

-- Q-A4 JDBC的第二条多表查询：已出成绩的个人成绩单。
-- 种子学生1001仅1条90.50，未出成绩不混入统计。
SELECT s.student_no, s.name, tc.class_code, c.name AS course_name,
       c.credits, e.score
FROM student s INNER JOIN enrollment e ON e.student_id = s.id
INNER JOIN teaching_class tc ON tc.id = e.teaching_class_id
INNER JOIN course c ON c.id = tc.course_id
WHERE s.id = 1001 AND e.status = 'ENROLLED' AND e.score IS NOT NULL
ORDER BY tc.class_code;

-- member-b/queries.sql
-- B-Q1: single-table condition and stable ordering; expected 6 rows in B seed data.
SELECT id, course_code, name, credits
FROM course
WHERE credits >= 3.0
ORDER BY credits DESC, course_code;

-- B-Q2: preserve teachers without classes; NULL class columns mean "not teaching".
-- Requires C's formal semester/teaching_class tables. Do not filter tc in WHERE.
SELECT t.id AS teacher_id, t.teacher_no, t.name AS teacher_name,
       tc.id AS teaching_class_id, tc.class_code,
       c.name AS course_name, s.name AS semester_name
FROM teacher t
LEFT JOIN teaching_class tc ON tc.teacher_id = t.id
LEFT JOIN course c ON c.id = tc.course_id
LEFT JOIN semester s ON s.id = tc.semester_id
ORDER BY t.teacher_no, tc.class_code;

-- B-Q3: courses actually offered in semester 1301, each course appears once.
-- "Offered" means that a teaching_class exists, regardless of enrollment count.
SELECT id, course_code, name, credits
FROM course
WHERE id IN (SELECT course_id FROM teaching_class WHERE semester_id = 1301)
ORDER BY course_code;

-- member-c/queries.sql
-- C-Q1 按班统计有效选课人数，阈值 1 返回 9 个班，阈值 0 时也可见零人班。
SELECT tc.id AS teaching_class_id, tc.class_code, COUNT(e.id) AS enrolled_count
FROM teaching_class tc
LEFT JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
GROUP BY tc.id, tc.class_code
HAVING COUNT(e.id) >= 1
ORDER BY tc.id;

-- C-Q2 各学期已开课程的成绩概况，按选课记录加权。1301/1201 预期为 2、2、75.00、50.00。
SELECT sem.id AS semester_id, sem.name AS semester_name,
       c.id AS course_id, c.name AS course_name,
       COUNT(e.id) AS enrolled_count, COUNT(e.score) AS graded_count,
       ROUND(AVG(e.score), 2) AS average_score,
       ROUND(100.0 * SUM(CASE WHEN e.score >= 60 THEN 1 ELSE 0 END)
             / NULLIF(COUNT(e.score), 0), 2) AS pass_rate
FROM teaching_class tc
JOIN semester sem ON sem.id = tc.semester_id
JOIN course c ON c.id = tc.course_id
LEFT JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
GROUP BY sem.id, sem.name, c.id, c.name
ORDER BY sem.id, c.id;

-- C-Q3 指定教学班的有效学生名单。2001 班预期仅学号 20260001，2009 班名单为空。
SELECT tc.id AS teaching_class_id, tc.class_code, s.student_no,
       s.name AS student_name, e.score
FROM teaching_class tc
JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
JOIN student s ON s.id = e.student_id
WHERE tc.id = 2001
ORDER BY s.student_no;
