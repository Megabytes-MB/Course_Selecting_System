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
