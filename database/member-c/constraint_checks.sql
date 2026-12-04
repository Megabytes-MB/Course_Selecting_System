-- 在已初始化的独立测试库中逐条执行。以下语句分别验证约束，每条均应被拒绝。
-- 1062：学期名重复
INSERT INTO semester(name, start_date, end_date) VALUES ('2026年秋季', '2026-09-01', '2027-01-15');
-- 3819：纯空白学期名或结束日期早于开始日
INSERT INTO semester(name, start_date, end_date) VALUES (CHAR(9), '2027-02-22', '2027-07-09');
INSERT INTO semester(name, start_date, end_date) VALUES ('日期倒置', '2027-07-09', '2027-02-22');
-- 1062：班号重复
INSERT INTO teaching_class(class_code, course_id, teacher_id, semester_id, capacity)
VALUES ('DB-01', 1201, 1101, 1301, 5);
-- 3819：班号纯空白，或容量为零
INSERT INTO teaching_class(class_code, course_id, teacher_id, semester_id, capacity)
VALUES ('   ', 1201, 1101, 1301, 5);
INSERT INTO teaching_class(class_code, course_id, teacher_id, semester_id, capacity)
VALUES ('BAD-CAP', 1201, 1101, 1301, 0);
-- 1452：对应教师不存在
INSERT INTO teaching_class(class_code, course_id, teacher_id, semester_id, capacity)
VALUES ('BAD-TEACHER', 1201, 999999, 1301, 5);
-- 1451：学期有教学班，或教学班仍有关联退课记录
DELETE FROM semester WHERE id = 1301;
DELETE FROM teaching_class WHERE id = 2009;
