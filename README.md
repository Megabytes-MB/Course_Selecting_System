# 高校学生选课与成绩管理系统

《数据库系统》课程大作业。学生按教学班选课，教师录入成绩，教务人员维护课程、学期和教学班。三个命令行模块共用一个 Java 入口，使用原生 JDBC 访问六张 MySQL 表。2026-12-04，PR #3 合入 `main`（`65b52a2`），主线包含三个模块、统一 SQL 和实验报告。[已合并的 PR #3](https://github.com/Megabytes-MB/Course_Selecting_System/pull/3) · [实验报告（PDF）](docs/integration/高校选课系统实验报告.pdf) · [报告排版源文件（HTML）](docs/integration/高校选课系统实验报告.html) · [数据库总览与六表 E-R 图](docs/integration/数据库总览.md) · [项目进度记录](docs/项目进度记录.md)

| 主菜单 | 表 | 可演示的功能 |
|---|---|---|
| 1 · A 学生与选课成绩 | `student`、`enrollment` | 学生增删改查、选退课、成绩录入与修改、选课明细、个人成绩单 |
| 2 · B 教师与课程 | `teacher`、`course` | 教师及课程增删改查、按学分查课、教师教学班、指定学期开课课程 |
| 3 · C 学期与教学班 | `semester`、`teaching_class` | 学期及教学班增删改查、调整容量、按人数筛班、学生名单、学期课程统计 |

**最终复验（2026-12-04）** 使用 `9b932c5` 全新导出的源码，在 JDK 17.0.21.1 与 MySQL 8.4.8 上构建成功。正式六表菜单通过 27/27，A 原值更新及空白字段专项通过 5/5，C 集成检查通过 11/11。主线合并提交 `65b52a2` 的应用、测试及 SQL 与该复验版本一致。[最终复验记录](evidence/member-c/最终集成复验-20261204.txt)

## 从全新检出启动

准备 MySQL Server 与命令行客户端 8.4 LTS、JDK 17、Maven 3.9。将 JDK 17 设置为 `JAVA_HOME`，把 JDK、Maven 和 MySQL 的可执行文件目录加入 `PATH`。`mvn -v` 显示当前用于构建的 JDK，Maven 会按工程配置解析 Connector/J 9.7.0 及运行依赖。

```powershell
git clone --branch main https://github.com/Megabytes-MB/Course_Selecting_System.git
cd Course_Selecting_System
mvn -v
```

### 1. 初始化六张表

以下命令在**仓库根目录的 Windows 命令提示符（cmd）**中运行。用具有相应权限的实验账号替换 `lab_user`，每条命令成功后再执行下一条。已有独立空库可从建表开始，并将后续库名改为同一个名称。

```bat
mysql -u lab_user -p -e "CREATE DATABASE course_selection_lab CHARACTER SET utf8mb4"
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\create_tables.sql
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\insert_data.sql
mysql --default-character-set=utf8mb4 -u lab_user -p course_selection_lab < database\query.sql
```

初始化后六张表各有 10 条虚构数据，最后一条命令执行 A 的 4 条、B 的 3 条、C 的 3 条查询。统一脚本保留各模块的源文件顺序。[脚本清单、执行顺序及预期结果](database/run-order.md)

### 2. 配置连接并编译

在仓库根目录的 PowerShell 中运行。已有本地配置时继续使用；首次运行会生成配置副本。

```powershell
if (-not (Test-Path '.\app\config\database.properties')) {
    Copy-Item '.\app\config\database.properties.example' '.\app\config\database.properties'
}
mvn -B -f .\app\pom.xml clean package
```

编辑 `app/config/database.properties` 并以 UTF-8 保存。`url` 中填写实际地址、端口和刚初始化的库名，例如 `jdbc:mysql://localhost:3306/course_selection_lab?characterEncoding=UTF-8&connectionTimeZone=LOCAL`。`user` 和 `password` 填写该库的实际凭据，本地配置由 Git 忽略。

### 3. 启动菜单并核对结果

```powershell
[Console]::InputEncoding = [Text.UTF8Encoding]::new($false)
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$OutputEncoding = [Console]::OutputEncoding
$dbConfig = (Resolve-Path '.\app\config\database.properties').Path
java '-Dfile.encoding=UTF-8' "-Ddb.config=$dbConfig" -cp '.\app\target\classes;.\app\target\dependency\*' edu.project.Main
```

完整种子上，在主菜单输入 `3` 进入 C 模块，选择 `14`，依次输入学期 `1301`、课程 `1201`。两个数据库系统教学班合计 2 条有效选课，2 条已评分，均分 75.00，及格率 50.00%。选择 `13` 并输入班号对应的 ID `2009`，可查看仅有退课记录的空名单。子菜单输入 `0` 返回，主菜单输入 `0` 退出。

## 在主线复现六表集成检查

集成脚本自行创建正式六表并插入三个模块的数据。先单独创建新的空测试库，例如 `member_c_test_local01`，并让实验账号拥有该库的建表和读写权限。库名须匹配 `member_c_test_[a-zA-Z0-9_]+`，每次完整重跑使用新的空库。可在 cmd 中执行：

```bat
mysql -u lab_user -p -e "CREATE DATABASE member_c_test_local01 CHARACTER SET utf8mb4"
```

从 `app/config/database.properties.example` 在本机另存为 `app/config/member-c-test.properties`，填写指向上述测试库的 JDBC 地址、账号及密码。在 PowerShell 中运行：

```powershell
.\tests\member-c\run-checks.ps1 -ConfigPath '.\app\config\member-c-test.properties'
```

脚本优先从 Maven 构建产物中定位驱动，也支持 `-DriverJar` 和 `-JavaHome` 指定本地路径。11 项检查覆盖正式六表、三条 C 查询、增删改查、统计口径、外键保护、容量边界、提交前回滚、最后一个名额的并发竞争、选课与缩容竞争，以及三个子菜单从正式 `Main` 进入后返回。成功时末行显示 `RESULT 11 / 11 passed`。[C 的集成检查程序](tests/member-c/ModuleChecks.java) · [JDK 17 全新检出实测](evidence/member-c/全新检出-JDK17-20261202.txt) · [C 用例详情](docs/member-c/04_测试报告.md) · [C 的证据目录](evidence/member-c/)

## 成员材料与交接

| 范围 | 文档与证据 |
|---|---|
| A 独立模块与历史验证 | [A 模块说明](docs/member-a/README.md) · [测试报告](docs/member-a/04_测试报告.md) · [MySQL、H2 及中文输入证据](evidence/member-a/验证状态.md) |
| B 教师课程与公共 Java 入口 | [B 文档索引](docs/member-b/README.md) · [正式六表 CRUD 与菜单联调记录](docs/member-b/06_正式六表CRUD记录.md) · [独立测试报告](docs/member-b/04_测试报告.md) · [运行截图与历史环境](evidence/member-b/验证状态.md) |
| C 模块设计与正式六表实验 | [需求与验收样例](docs/member-c/01_需求分析.md) · [局部 E-R 图](docs/member-c/02_概念设计.md) · [规范化分析](docs/member-c/03_逻辑设计与规范化.md) · [全组实验报告](docs/integration/高校选课系统实验报告.pdf) |
| 共享接口 | [集成基线](contracts/integration-baseline.md) · [A 接口](contracts/student-enrollment.md) · [B 接口](contracts/teacher-course.md) · [C 接口](contracts/semester-teaching.md) · [公共 Java 接口](contracts/java-interface.md) · [六表集成交接](contracts/database-integration.md) |

A 已完成技术复审并合并 PR #3。B、C 已确认各自的接口、报告及 AI 使用记录。按共享基线，接口确认 2/3，联合清单完成 13/14；A 对本人接口、报告和 AI 评价的明确签认仍待登记。[A 的复审说明](https://api.github.com/repos/Megabytes-MB/Course_Selecting_System/issues/events/38191054429) · [B 的确认](https://github.com/Megabytes-MB/Course_Selecting_System/pull/3#issuecomment-7346955850) · [C 的确认](docs/项目进度记录.md#成员-c-确认记录) · [联合验收清单](contracts/integration-baseline.md#12-联合测试和完成标准)

## 12 月 2 日的修复与现场验收

主线 `a8bdb90` 已包含 A 的修复 `98c1269`。启用 `useAffectedRows=true` 时，学生资料和成绩可按原值重复保存。C 在 `9b932c5` 同步了学生学号、姓名和专业的三个非空白约束。12 月 2 日 A 的 H2 独立回归通过 18 组，MySQL 8.0.46 专项回归通过 5 组。[修复与复现说明](docs/member-a/07_PR3边界修复记录.md)

12 月 2 日，A 在 C 分支 `36ba5ab` 的正式六表上完成菜单验收。27 项自动检查通过，8 张截图已保存。本人经浏览器实时页键入的中文与独立 JDBC 读回一致。当次环境为 MySQL 8.0.46、JDK 21.0.10，编译目标为 Java 17。

- [正式验收状态和证据范围](evidence/integration/正式菜单验收状态-20261202.md)
- [A完整流程](docs/member-a/07_正式六表菜单验收.md)、[B的CRUD补验](docs/member-b/06_正式六表CRUD记录.md)
- [8张截图与哈希清单](evidence/integration/screenshots/README.md)

截图保留了修复前的人工操作过程。A 的[个人报告](output/pdf/member-a/成员A设计与验证报告.pdf)是 11 月 25 日阶段快照。全组交付使用首页的实验报告及项目进度记录。
