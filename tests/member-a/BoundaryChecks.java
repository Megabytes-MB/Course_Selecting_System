package edu.project.student;

import edu.project.student.dao.*;
import edu.project.student.model.Student;
import edu.project.student.service.GradeService;
import java.io.Reader;
import java.lang.reflect.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** Non-destructive regression on an existing member_a_test_* database.
 * Data writes are rolled back; whitespace DDL uses a unique table that this run alone creates/drops.
 */
public final class BoundaryChecks {
    @FunctionalInterface interface Check { void run() throws Exception; }
    private static final StudentDAO students = new StudentDAO();
    private static final EnrollmentDAO enrollments = new EnrollmentDAO();
    private static int passed;

    public static void main(String[] args) throws Exception {
        try { run(Path.of(args[0]),Path.of(args[1])); }
        catch (SQLException failure) {
            System.err.println("MySQL boundary checks failed: SQLState=" + failure.getSQLState() + ", code=" + failure.getErrorCode());
            System.exit(1);
        }
    }

    private static void run(Path root, Path configPath) throws Exception {
        Properties config = new Properties();
        try (Reader r = Files.newBufferedReader(configPath)) { config.load(r); }
        String rawUrl = config.getProperty("url","");
        if (!rawUrl.matches("jdbc:mysql://[^/]+/member_a_test_[A-Za-z0-9_]+(?:\\?.*)?"))
            throw new IllegalArgumentException("仅接受已有的member_a_test_专用测试库");
        String[] parts = rawUrl.split("\\?",2);
        List<String> options = new ArrayList<>();
        if (parts.length > 1) for (String option : parts[1].split("&"))
            if (!option.isBlank() && !option.toLowerCase(Locale.ROOT).startsWith("useaffectedrows=")) options.add(option);
        options.add("useAffectedRows=true");
        String url = parts[0] + "?" + String.join("&",options);
        ConnectionProvider connections = () -> DriverManager.getConnection(url,config.getProperty("user"),config.getProperty("password"));
        try (Connection c = connections.open()) {
            System.out.println("Database: " + c.getMetaData().getDatabaseProductName() + " " + c.getMetaData().getDatabaseProductVersion()
                    + "; JDBC " + c.getMetaData().getDriverVersion() + "; useAffectedRows=true");
            Student original;
            try (Statement p = c.createStatement(); ResultSet row = p.executeQuery("SELECT id FROM student ORDER BY id LIMIT 1")) {
                if (!row.next()) throw new IllegalStateException("测试库没有学生数据");
                original = students.findById(c,row.getLong(1)).orElseThrow();
            }
            c.setAutoCommit(false);
            try {
                check("B01 unchanged student update counts zero and succeeds", () -> {
                    try (PreparedStatement p = c.prepareStatement("UPDATE student SET name=name WHERE id=?")) {
                        p.setLong(1,original.id()); require(p.executeUpdate() == 0,"未实际启用useAffectedRows");
                    }
                    require(students.update(c,original.id(),original.studentNo(),original.name(),original.major()),"原值保存误报失败");
                    require(students.update(c,original.id()," " + original.studentNo() + " "," " + original.name() + " "," " + original.major() + " "),"未按清理后的字段识别原值保存");
                    require(!students.update(c,-1,"MISSING","不存在","专业"),"不存在的学生被误报成功");
                });
                check("B02 changed student values persist inside transaction", () -> {
                    require(students.update(c,original.id(),original.studentNo(),"边界验证姓名","边界验证专业"),"实际修改失败");
                    Student changed = students.findById(c,original.id()).orElseThrow();
                    require(changed.name().equals("边界验证姓名") && changed.major().equals("边界验证专业"),"修改值未读回");
                });
            } finally { c.rollback(); c.setAutoCommit(true); }
            require(students.findById(c,original.id()).orElseThrow().equals(original),"学生回滚后不一致");

            long enrollmentId, studentId, classId; BigDecimal score;
            try (Statement p = c.createStatement(); ResultSet row = p.executeQuery(
                    "SELECT id,student_id,teaching_class_id,score FROM enrollment WHERE status='ENROLLED' AND score IS NOT NULL ORDER BY id LIMIT 1")) {
                if (!row.next()) throw new IllegalStateException("测试库没有已评分的有效选课");
                enrollmentId=row.getLong(1); studentId=row.getLong(2); classId=row.getLong(3); score=row.getBigDecimal(4);
            }
            // The production service owns its connection. Only the regression proxy rolls back on close.
            ConnectionProvider rollbackOnly = () -> {
                Connection real=connections.open();
                return (Connection)Proxy.newProxyInstance(BoundaryChecks.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,values) -> {
                    if (method.getName().equals("commit")) return null;
                    if (method.getName().equals("close")) { try {real.rollback();} finally {real.close();} return null; }
                    try { return method.invoke(real,values); } catch(InvocationTargetException e) {throw e.getCause();}
                });
            };
            check("B03 same score and equivalent scale accepted through GradeService", () -> {
                new GradeService(rollbackOnly).record(studentId,classId,score);
                new GradeService(rollbackOnly).record(studentId,classId,score.setScale(4));
                try (PreparedStatement p=c.prepareStatement("SELECT score FROM enrollment WHERE id=?")) {
                    p.setLong(1,enrollmentId);
                    try(ResultSet row=p.executeQuery()) {require(row.next() && score.compareTo(row.getBigDecimal(1))==0,"成绩被测试修改");}
                }
            });
            check("B04 score fallback still rejects absent or withdrawn record", () -> {
                c.setAutoCommit(false);
                try {
                    rejectsSql(() -> enrollments.setScore(c,-1,BigDecimal.TEN));
                    try (Statement p=c.createStatement();ResultSet row=p.executeQuery("SELECT id FROM enrollment WHERE status='WITHDRAWN' ORDER BY id LIMIT 1")) {
                        if (!row.next()) throw new IllegalStateException("测试库没有退课种子");
                        long withdrawn=row.getLong(1); rejectsSql(() -> enrollments.setScore(c,withdrawn,BigDecimal.TEN));
                    }
                } finally {c.rollback(); c.setAutoCommit(true);}
            });
            check("B05 new DDL rejects all-blank values in all three text columns", () -> whitespace(c,root));
        }
        System.out.println("RESULT: " + passed + " / 5 passed; existing data preserved; scratch table removed.");
    }

    private static void whitespace(Connection c, Path root) throws Exception {
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,12);
        String table="member_a_boundary_"+suffix;
        String ddl=Files.readString(root.resolve("database/member-a/01_create_student.sql"))
                .replace("CREATE TABLE student", "CREATE TABLE " + table)
                .replace("ck_student_no", "ck_student_no_"+suffix)
                .replace("ck_student_name", "ck_student_name_"+suffix)
                .replace("ck_student_major", "ck_student_major_"+suffix);
        boolean created=false;
        try (Statement schema=c.createStatement()) {
            schema.execute(ddl); created=true;
            try(PreparedStatement insert=c.prepareStatement("INSERT INTO " + table + "(student_no,name,major) VALUES(?,?,?)")) {
                for(int column=1;column<=3;column++) {
                    for(String blank:List.of(" ","\t","\n","\r\n"," \t\n ","\u3000")) {
                        insert.setString(1,"CHECK");insert.setString(2,"中文验证");insert.setString(3,"软件工程");insert.setString(column,blank);
                        try {insert.executeUpdate(); throw new AssertionError("纯空白字段被接受，列="+column);}
                        catch(SQLException rejected) {if(rejected.getErrorCode()!=3819) throw rejected;}
                    }
                }
                insert.setString(1,"CHECK-OK");insert.setString(2,"中文验证");insert.setString(3,"\t软件工程\n");
                require(insert.executeUpdate()==1,"正常中文值被新约束拒绝");
            }
        } finally {
            if(created) try(Statement cleanup=c.createStatement()) {cleanup.execute("DROP TABLE " + table);}
        }
    }
    private static void check(String name, Check check) throws Exception {check.run();passed++;System.out.println("PASS " + name);}
    private static void require(boolean condition,String message) {if(!condition)throw new AssertionError(message);}
    private static void rejectsSql(Check check) throws Exception {
        try {check.run();} catch(SQLException expected) {return;}
        throw new AssertionError("缺失或退课的选课记录被误报成功");
    }
}