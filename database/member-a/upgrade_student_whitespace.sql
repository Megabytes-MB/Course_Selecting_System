-- 成员A旧测试库的非空白约束升级；仅适用于已存在student表的MySQL 8.x。
-- 不清空、不修改数据。先执行下面的检查；如有返回记录，人工核对并修正后再运行ALTER。
-- MySQL DDL会隐式提交。升级脚本只运行一次；全新库直接使用01_create_student.sql。
SELECT id, student_no, name, major
FROM student
WHERE NOT REGEXP_LIKE(student_no, '[^[:space:]]')
   OR NOT REGEXP_LIKE(name, '[^[:space:]]')
   OR NOT REGEXP_LIKE(major, '[^[:space:]]');

-- 保留已有约束，追加覆盖制表符、换行等空白的检查。
-- 如果现有数据不满足约束，ALTER应失败；不能靠自动清洗掩盖业务数据问题。
ALTER TABLE student
    ADD CONSTRAINT ck_student_no_whitespace CHECK (REGEXP_LIKE(student_no, '[^[:space:]]')),
    ADD CONSTRAINT ck_student_name_whitespace CHECK (REGEXP_LIKE(name, '[^[:space:]]')),
    ADD CONSTRAINT ck_student_major_whitespace CHECK (REGEXP_LIKE(major, '[^[:space:]]'));
