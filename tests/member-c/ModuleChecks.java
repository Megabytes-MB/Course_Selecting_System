package edu.project.teaching.checks;

import edu.project.Main;
import edu.project.common.DBUtil;
import edu.project.student.ConnectionProvider;
import edu.project.student.service.BusinessException;
import edu.project.student.service.EnrollmentService;
import edu.project.teaching.service.TeachingClassService;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Scanner;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/** Integration checks on a fresh MySQL database, using all three members' production SQL and Java. */
public final class ModuleChecks {
    private static final List<String> SCRIPTS = List.of(
            "member-a/01_create_student.sql", "member-b/02_create_teacher_course.sql",
            "member-c/03_create_semester_teaching.sql", "member-a/04_create_enrollment.sql",
            "member-a/11_seed_student.sql", "member-b/12_seed_teacher_course.sql",
            "member-c/13_seed_semester_teaching.sql", "member-a/14_seed_enrollment.sql");
    private static final Set<Long> ACTIVE_CLASSES = Set.of(2001L, 2002L, 2003L, 2004L, 2005L, 2006L, 2007L, 2008L, 2010L);
    private final Path database;
    private final TeachingClassService service = new TeachingClassService();
    private int passed;

    public static void main(String[] args) throws Exception {
        new ModuleChecks(Path.of(args[0]).resolve("database")).run();
    }

    private ModuleChecks(Path database) {
        this.database = database;
    }

    private void run() throws Exception {
        try (Connection setup = DBUtil.getConnection(); Statement statement = setup.createStatement()) {
            String schema;
            try (ResultSet rs = statement.executeQuery("SELECT DATABASE()")) {
                rs.next();
                schema = rs.getString(1);
            }
            if (schema == null || !schema.matches("member_c_test_[a-zA-Z0-9_]+")) {
                throw new IllegalStateException("请选择新的 member_c_test_* 专用空库。");
            }
            // Only one run may initialize this catalog. The session owns the lock until close.
            try (PreparedStatement lock = setup.prepareStatement("SELECT GET_LOCK(?, 0)")) {
                lock.setString(1, schema);
                try (ResultSet rs = lock.executeQuery()) {
                    rs.next();
                    require(rs.getInt(1) == 1, "另一组检查已占用此测试库");
                }
            }
            try (ResultSet objects = statement.executeQuery("SHOW FULL TABLES")) {
                if (objects.next()) throw new IllegalStateException("测试库已有表或视图，已停止；请选择新的空库。");
            }
            System.out.printf("实际环境：%s %s | JDBC %s | Java %s%n",
                    setup.getMetaData().getDatabaseProductName(), setup.getMetaData().getDatabaseProductVersion(),
                    setup.getMetaData().getDriverVersion(), System.getProperty("java.version"));
            for (String script : SCRIPTS) {
                for (String sql : statements(script)) statement.execute(sql);
            }
            check("C01 正式六表建库及初始化", () -> {
                for (String table : List.of("student", "teacher", "course", "semester", "teaching_class", "enrollment")) {
                    require(scalar("SELECT COUNT(*) FROM " + table) == 10, table + " 行数");
                }
                require(scalar("SELECT COUNT(*) FROM teaching_class WHERE id BETWEEN 2001 AND 2010 AND capacity >= 3") == 10, "班号与初始容量");
                System.out.println("6 张核心表各 10 行，教学班 2001–2010 初始容量均至少为 3。");
            });
            check("C02 文件中的三条查询", this::verifySql);
            check("C03 学期/教学班 CRUD 与日期边界", this::crud);
            check("C04 外键与历史选课保护", this::foreignKeys);
            check("C05 名单与人数阈值", this::roster);
            check("C06 空成绩、零分、及格线及跨班汇总", this::statistics);
            check("C07 缩容等于人数、低于人数及非正容量", this::capacityBoundary);
            check("C08 写入后、提交前异常回滚", this::rollback);
            check("C09 两位学生竞争最后一席", () -> race(false));
            check("C10 选课与缩容竞争", () -> race(true));
            check("C11 正式 Main 进入三个子菜单，共享输入后返回", this::menus);
            require(scalar("SELECT COUNT(*) FROM enrollment") == 10, "恢复选课种子");
            require(scalar("SELECT COUNT(*) FROM semester") == 10 && scalar("SELECT COUNT(*) FROM teaching_class") == 10,
                    "恢复学期和教学班种子");
            System.out.printf("RESULT %d / 11 passed%n", passed);
        }
    }

    // The production files use one or more standard SQL statements plus line comments.
    private List<String> statements(String path) throws Exception {
        String sql;
        try (var lines = Files.lines(database.resolve(path), StandardCharsets.UTF_8)) {
            sql = lines.filter(line -> !line.stripLeading().startsWith("--")).collect(Collectors.joining("\n"));
        }
        return Arrays.stream(sql.split(";")).map(String::strip).filter(part -> !part.isEmpty()).toList();
    }

    private void verifySql() throws Exception {
        List<String> queries = statements("member-c/queries.sql");
        require(queries.size() == 3, "C 查询数量");
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement()) {
            try (ResultSet result = st.executeQuery(queries.get(0))) {
                Set<Long> actual = new TreeSet<>();
                while (result.next()) {
                    require(result.getInt("enrolled_count") == 1, "阈值查询计数");
                    require(actual.add(result.getLong("teaching_class_id")), "教学班被重复统计");
                }
                require(actual.equals(ACTIVE_CLASSES), "阈值查询的班号");
                System.out.println("阈值 1 的教学班 = " + actual);
            }
            try (ResultSet result = st.executeQuery(queries.get(1))) {
                boolean found = false, empty = false;
                while (result.next()) {
                    if (result.getLong("semester_id") == 1301 && result.getLong("course_id") == 1201) {
                        require(!found && result.getInt("enrolled_count") == 2 && result.getInt("graded_count") == 2, "跨班计数");
                        number(result.getBigDecimal("average_score"), "75");
                        number(result.getBigDecimal("pass_rate"), "50");
                        System.out.printf("学期 1301 / 课程 1201：2 人次、已评分 2、均分 %s、及格率 %s%%%n",
                                result.getBigDecimal("average_score"), result.getBigDecimal("pass_rate"));
                        found = true;
                    }
                    if (result.getLong("semester_id") == 1302 && result.getLong("course_id") == 1208) {
                        require(!empty && result.getInt("enrolled_count") == 0 && result.getInt("graded_count") == 0
                                && result.getBigDecimal("average_score") == null && result.getBigDecimal("pass_rate") == null,
                                "仅退课组应保留且成绩统计为空");
                        empty = true;
                    }
                }
                require(found && empty, "遗漏课程组");
            }
            try (ResultSet result = st.executeQuery(queries.get(2))) {
                require(result.next() && result.getLong("teaching_class_id") == 2001
                        && "20260001".equals(result.getString("student_no")), "班级名单");
                number(result.getBigDecimal("score"), "90.50");
                require(!result.next(), "2001 应只有一个学生");
            }
        }
    }

    private void crud() throws Exception {
        LocalDate day = LocalDate.of(2027, 3, 1);
        long semester = service.addSemester("验收-同日学期", day, day);
        require(service.semester(semester).isPresent(), "查询新增学期");
        require(service.updateSemester(semester, "验收-新名称", day, day.plusDays(1)), "更新学期");
        expect(IllegalArgumentException.class, () -> service.addSemester("验收-倒序", day, day.minusDays(1)));
        long id = service.addClass("CHECK-C-01", 1201, 1101, semester, 3);
        require(service.teachingClass(id).isPresent(), "查询新增教学班");
        require(service.updateClass(id, "CHECK-C-02", 1202, 1102, semester), "更新教学班");
        verifyMatchedRowUpdates(semester, id, day);
        require(scalar("SELECT COUNT(*) FROM teaching_class WHERE class_code='CHECK-C-02' AND course_id=1202 AND teacher_id=1102 AND capacity=3") == 1,
                "更新后的教学班字段");
        require(scalar("SELECT COUNT(*) FROM semester WHERE name='验收-新名称' AND end_date='2027-03-02'") == 1, "更新后的学期字段");
        require(service.deleteClass(id) && service.teachingClass(id).isEmpty(), "删除教学班");
        require(service.deleteSemester(semester) && service.semester(semester).isEmpty(), "删除学期");
        require(scalar("SELECT COUNT(*) FROM semester WHERE name='验收-倒序'") == 0, "倒序日期未写入");
    }

    private static void verifyMatchedRowUpdates(long semester, long teachingClass, LocalDate day) throws Exception {
        Properties config = new Properties();
        try (var reader = Files.newBufferedReader(Path.of(System.getProperty("db.config")), StandardCharsets.UTF_8)) {
            config.load(reader);
        }
        String[] parts = config.getProperty("url").split("\\?", 2);
        String otherOptions = parts.length == 1 ? "" : Arrays.stream(parts[1].split("&"))
                .filter(value -> !value.isBlank() && !value.toLowerCase(Locale.ROOT).startsWith("useaffectedrows="))
                .collect(Collectors.joining("&"));
        String url = parts[0] + "?useAffectedRows=true" + (otherOptions.isEmpty() ? "" : "&" + otherOptions);
        ConnectionProvider affectedRows = () -> DriverManager.getConnection(url, config.getProperty("user"), config.getProperty("password"));
        try (Connection c = affectedRows.open(); PreparedStatement st = c.prepareStatement("UPDATE semester SET name=name WHERE id=?")) {
            st.setLong(1, semester);
            require(st.executeUpdate() == 0, "MySQL 对已存在且值未改变的行须报告 0 条更新");
        }
        TeachingClassService changed = new TeachingClassService(affectedRows::open);
        require(changed.updateSemester(semester, "验收-新名称", day, day.plusDays(1)), "相同学期值重复更新");
        require(changed.updateClass(teachingClass, "CHECK-C-02", 1202, 1102, semester), "相同教学班值重复更新");
        require(!changed.updateSemester(999999, "验收-不存在", day, day.plusDays(1)), "不存在的学期必须报告未更新");
        require(!changed.updateClass(999999, "CHECK-MISSING", 1202, 1102, semester), "不存在的教学班必须报告未更新");
        System.out.println("useAffectedRows=true：原值 JDBC 更新计数为 0；学期和教学班服务均识别存在行，拒绝缺失行。");
    }

    private void foreignKeys() throws Exception {
        expectIntegrityFailure(() -> service.addClass("CHECK-C-BADFK", 1201, 999999, 1301, 3));
        expectIntegrityFailure(() -> service.deleteSemester(1301));
        expectIntegrityFailure(() -> service.deleteClass(2009));
        require(scalar("SELECT COUNT(*) FROM teaching_class WHERE class_code='CHECK-C-BADFK'") == 0, "非法外键无残留");
        require(service.teachingClass(2009).isPresent() && service.semester(1301).isPresent(), "已引用记录保留");
    }

    private void roster() throws Exception {
        var rows = service.roster(2001);
        require(rows.size() == 1 && "20260001".equals(rows.get(0).studentNo()), "2001 名单");
        require(service.roster(2009).isEmpty(), "退课记录不在名单内");
        var zero = service.classCounts(0);
        require(zero.size() == 10 && zero.stream().anyMatch(row -> row.classId() == 2009 && row.enrolled() == 0), "零人数班");
        var nonzero = service.classCounts(1);
        require(nonzero.size() == 9 && nonzero.stream().map(row -> row.classId()).collect(Collectors.toSet()).equals(ACTIVE_CLASSES), "DAO 阈值");
    }

    private void statistics() throws Exception {
        verifyGroup(1301,1201,2,2,"75","50");
        verifyGroup(1302,1202,1,0,null,null);
        verifyGroup(1302,1203,1,1,"0","0");
        verifyGroup(1302,1205,1,1,"60","100");
        verifyGroup(1302,1208,0,0,null,null);
    }

    private void verifyGroup(long semester, long course, int enrolled, int graded, String average, String rate) throws Exception {
        var row = service.statistics(semester, course).orElseThrow();
        require(row.enrolled() == enrolled && row.graded() == graded, "课程组人数 " + course);
        number(row.average(), average);
        number(row.passRate(), rate);
    }

    private void capacityBoundary() throws Exception {
        long old = capacity();
        try {
            new EnrollmentService(DBUtil::getConnection).enroll(1010, 2001);
            service.adjustCapacity(2001, 2);
            expect(IllegalArgumentException.class, () -> service.adjustCapacity(2001, 1));
            expect(IllegalArgumentException.class, () -> service.adjustCapacity(2001, 0));
            require(capacity() == 2 && enrollmentCount() == 2, "被拒后人数和容量应为 2/2");
        } finally {
            restore2001(old);
        }
    }

    private void rollback() throws Exception {
        long old = capacity();
        AtomicBoolean commitReached = new AtomicBoolean(), rollbackCalled = new AtomicBoolean();
        ConnectionProvider fault = () -> {
            Connection actual = DBUtil.getConnection();
            return (Connection) Proxy.newProxyInstance(ModuleChecks.class.getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        if ("commit".equals(method.getName())) {
                            commitReached.set(true);
                            try (Statement st = actual.createStatement(); ResultSet rs = st.executeQuery("SELECT capacity FROM teaching_class WHERE id=2001")) {
                                rs.next();
                                require(rs.getLong(1) == old + 1, "故障注入前必须已实际写入新容量");
                            }
                            throw new SQLException("C08 injected commit failure", "45000");
                        }
                        if ("rollback".equals(method.getName())) rollbackCalled.set(true);
                        return invoke(actual, method, args);
                    });
        };
        SQLException failure = expect(SQLException.class, () -> new TeachingClassService(fault::open).adjustCapacity(2001, Math.toIntExact(old + 1)));
        require("45000".equals(failure.getSQLState()) && commitReached.get() && rollbackCalled.get(), "必须在写后失败并实际调用 rollback");
        require(capacity() == old, "从另一条连接读回应为原容量");
        System.out.printf("提交前已观察到容量 %d，回滚后独立连接读回 %d。%n", old + 1, old);
    }

    private void race(boolean shrink) throws Exception {
        long old = capacity();
        service.adjustCapacity(2001, 2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockAttempts = new CountDownLatch(2);
        ConnectionProvider paired = () -> trackClassLock(DBUtil.getConnection(), lockAttempts);
        // A third session holds the row until both real service calls reach SELECT ... FOR UPDATE.
        try (Connection blocker = DBUtil.getConnection(); Statement hold = blocker.createStatement()) {
            blocker.setAutoCommit(false);
            try (ResultSet row = hold.executeQuery("SELECT id FROM teaching_class WHERE id=2001 FOR UPDATE")) {
                require(row.next(), "缺少并发演示班 2001");
            }
            EnrollmentService a = new EnrollmentService(paired);
            TeachingClassService c = new TeachingClassService(paired::open);
            Future<Boolean> enrollment = pool.submit(() -> enroll(a, 1010));
            Callable<Boolean> second = shrink ? () -> {
                try { c.adjustCapacity(2001, 1); return true; }
                catch (IllegalArgumentException expected) { return false; }
            } : () -> enroll(a, 1009);
            Future<Boolean> other = pool.submit(second);
            require(lockAttempts.await(15, TimeUnit.SECONDS), "两条业务连接都须尝试锁定教学班");
            require(!enrollment.isDone() && !other.isDone(), "释放教学班行锁前，两项业务均应尚未提交");
            blocker.commit();
            boolean firstWon = enrollment.get(30, TimeUnit.SECONDS);
            boolean secondWon = other.get(30, TimeUnit.SECONDS);
            require(firstWon != secondWon, "必须恰有一个成功");
            long count = enrollmentCount(), actual = capacity();
            int expected = shrink && secondWon ? 1 : 2;
            require(count == expected && actual == expected, "并发后人数与容量");
            System.out.printf("选课(1010)=%s，%s=%s，最终人数/容量=%d/%d。%n",
                    firstWon, shrink ? "缩容至1" : "选课(1009)", secondWon, count, actual);
        } finally {
            pool.shutdownNow();
            if (!pool.awaitTermination(30, TimeUnit.SECONDS)) throw new IllegalStateException("并发操作未结束");
            restore2001(old);
        }
    }

    private static Connection trackClassLock(Connection actual, CountDownLatch attempts) {
        return (Connection) Proxy.newProxyInstance(ModuleChecks.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    Object result = invoke(actual, method, args);
                    if (!"prepareStatement".equals(method.getName())) return result;
                    String sql = ((String) args[0]).toLowerCase(Locale.ROOT);
                    if (!sql.contains("teaching_class") || !sql.contains("for update")) return result;
                    return Proxy.newProxyInstance(ModuleChecks.class.getClassLoader(), new Class<?>[]{PreparedStatement.class},
                            (statementProxy, operation, values) -> {
                                if ("executeQuery".equals(operation.getName())) {
                                    require(!actual.getAutoCommit() && actual.getTransactionIsolation() == Connection.TRANSACTION_READ_COMMITTED,
                                            "行锁应在 READ COMMITTED 事务内获取");
                                    attempts.countDown();
                                }
                                return invoke(result, operation, values);
                            });
                });
    }

    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException failure) { throw failure.getCause(); }
    }

    private static boolean enroll(EnrollmentService a, long student) throws SQLException {
        try { a.enroll(student, 2001); return true; }
        catch (BusinessException expected) { return false; }
    }

    private void restore2001(long old) throws SQLException {
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement()) {
            // These students have no seeded relationship to 2001. Remove only the test insertions.
            st.executeUpdate("DELETE FROM enrollment WHERE teaching_class_id=2001 AND student_id IN (1009,1010)");
        }
        service.adjustCapacity(2001, Math.toIntExact(old));
    }

    private void menus() throws Exception {
        PrintStream previous = System.out;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (Scanner input = new Scanner("1\n2\n1002\n0\n2\n7\n1201\n0\n3\n13\n2001\n0\n0\n尾标\n");
             PrintStream captured = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(captured);
            Main.run(input);
            require(input.hasNextLine() && "尾标".equals(input.nextLine()), "三个子菜单返回后共享输入可用");
        } finally {
            System.setOut(previous);
        }
        String output = bytes.toString(StandardCharsets.UTF_8);
        System.out.print(output);
        require(output.contains("20260002") && output.contains("陈雨"), "A 菜单的正式学生查询");
        require(output.contains("CS001") && output.contains("数据库系统"), "B 菜单的正式课程查询");
        require(output.contains("20260001") && output.contains("林晨"), "经正式 Main 调用 C 的真实教学班名单");
    }

    private static long capacity() throws SQLException {
        return scalar("SELECT capacity FROM teaching_class WHERE id=2001");
    }
    private static long enrollmentCount() throws SQLException {
        return scalar("SELECT COUNT(*) FROM enrollment WHERE teaching_class_id=2001 AND status='ENROLLED'");
    }
    private static long scalar(String sql) throws SQLException {
        try (Connection c = DBUtil.getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            if (!rs.next()) throw new AssertionError("读取标量失败");
            return rs.getLong(1);
        }
    }
    private static void number(BigDecimal actual, String expected) {
        require(expected == null ? actual == null : actual != null && actual.compareTo(new BigDecimal(expected)) == 0,
                "预期 " + expected + "，实得 " + actual);
    }
    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
    @FunctionalInterface private interface Check { void run() throws Exception; }

    private void check(String name, Check body) throws Exception {
        body.run();
        passed++;
        System.out.println("PASS " + name);
    }
    private static <T extends Exception> T expect(Class<T> type, Check body) throws Exception {
        try { body.run(); }
        catch (Exception e) {
            if (type.isInstance(e)) return type.cast(e);
            throw e;
        }
        throw new AssertionError("应拒绝操作：" + type.getSimpleName());
    }
    private static void expectIntegrityFailure(Check body) throws Exception {
        SQLException failure = expect(SQLException.class, body);
        require(failure.getSQLState() != null && failure.getSQLState().startsWith("23"),
                "应为外键完整性错误，实际 SQLState=" + failure.getSQLState());
    }
}
