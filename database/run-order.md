# 六表建库与查询顺序

从仓库根目录启动 Windows 命令提示符，使用 MySQL 命令行客户端批量执行。目标环境为 MySQL 8.4 LTS、InnoDB、`utf8mb4`。把示例账号 `lab_user` 和数据库名换成本次实验使用的值。下面以有建库权限的账号为例。

```bat
mysql -u lab_user -p -e "CREATE DATABASE course_selection_lab CHARACTER SET utf8mb4"
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\create_tables.sql
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\insert_data.sql
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\query.sql
```

已有空实验库可从第二条命令开始。每一条成功退出后再运行下一条，初始化仅执行一次。默认批处理模式会在首个 SQL 错误处退出，连接关闭时初始化事务回滚。MySQL DDL 会隐式提交，建表中断后先查看错误和已建表清单，可改用新的空实验库复现。三个统一文件均为完整 SQL，也可在其他客户端按相同顺序执行；遇错即停，初始化出错时回滚未提交的事务。

## 统一文件与成员源文件

| 统一文件 | 内容，按执行顺序排列 | 依赖 |
|---|---|---|
| [create_tables.sql](create_tables.sql) | [01 学生](member-a/01_create_student.sql) → [02 教师与课程](member-b/02_create_teacher_course.sql) → [03 学期与教学班](member-c/03_create_semester_teaching.sql) → [04 选课](member-a/04_create_enrollment.sql) | 教学班引用教师、课程和学期；选课引用学生和教学班 |
| [insert_data.sql](insert_data.sql) | [11 学生](member-a/11_seed_student.sql) → [12 教师与课程](member-b/12_seed_teacher_course.sql) → [13 学期与教学班](member-c/13_seed_semester_teaching.sql) → [14 选课](member-a/14_seed_enrollment.sql) | 源数据按外键顺序汇总到一个事务。完成后 6 张表各有 10 行 |
| [query.sql](query.sql) | [A 的 4 条查询](member-a/queries.sql) → [B 的 3 条查询](member-b/queries.sql) → [C 的 3 条查询](member-c/queries.sql) | 使用已初始化的六表，共输出 10 个结果集 |

统一 SQL 按表中顺序拼接各成员源文件，注释标出原始路径。维护时先修改所属模块，再同步对应的统一文件。单独执行成员脚本时，也应使用相同顺序。成员独立测试目录中的依赖夹具仅用于对应模块测试。

自集成版本 `9b932c5` 起，统一建表脚本与 A 的源脚本都要求学生学号、姓名和专业至少包含一个非空白字符。全新空库直接执行上述统一脚本。已使用旧约束的测试库可先按 [A 的升级脚本](member-a/upgrade_student_whitespace.sql)查询既有数据，再按脚本说明处理。

## 导入后的核对

```sql
SELECT 'student' AS table_name, COUNT(*) AS row_count FROM student
UNION ALL SELECT 'teacher', COUNT(*) FROM teacher
UNION ALL SELECT 'course', COUNT(*) FROM course
UNION ALL SELECT 'semester', COUNT(*) FROM semester
UNION ALL SELECT 'teaching_class', COUNT(*) FROM teaching_class
UNION ALL SELECT 'enrollment', COUNT(*) FROM enrollment;
```

- A 的种子包含 9 条有效选课和 1 条退课。C 的人数阈值取 1，应得到 9 个教学班。班 `2009` 仅有退课记录。
- 学期 `1301` 的课程 `1201` 有两个班 `2001`、`2005`，分数分别为 90.50 和 59.50。B 的开课查询得到一门课程，C 的统计得到 2 条有效选课、2 条已评分记录、均分 75.00 和及格率 50.00%。
- B 的教师查询应保留无教学班的教师 `1110`，C 的 `2001` 班名单应列出学生 `20260001`。

各模块 `constraint_checks.sql` 列出预期报错的语句，使用独立测试库逐条执行。教学班容量低于有效选课数的校验依赖服务层事务，在 Java 测试中验证。[C 的约束用例](member-c/constraint_checks.sql) · [数据库总览](../docs/integration/数据库总览.md)
