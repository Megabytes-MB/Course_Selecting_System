import edu.project.Main;
import edu.project.common.DBUtil;
import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/** Uses the real Main and independently reads committed data. Never resets a database. */
public final class FormalMenuAcceptance {
    private static final String token = "V" + Long.toString(System.currentTimeMillis(), 36);
    private static int passed;
    private static String menu(String title, String... lines) {
        String input = String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream original = System.out;
        try (PrintStream capture = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
            System.setOut(capture);
            Main.run(new Scanner(input));
        } finally { System.setOut(original); }
        String output = bytes.toString(StandardCharsets.UTF_8);
        System.out.println("\n=== " + title + " ===\n[自动 UTF-8 输入，非本人键盘验证]\n" + input + "[正式 Main 输出]\n" + output);
        return output;
    }
    private static List<List<String>> rows(String sql, Object... values) throws SQLException {
        try (Connection c = DBUtil.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            for (int i=0;i<values.length;i++) p.setObject(i+1,values[i]);
            try (ResultSet r=p.executeQuery()) {
                List<List<String>> result=new ArrayList<>();
                while(r.next()) {
                    List<String> row=new ArrayList<>();
                    for(int i=1;i<=r.getMetaData().getColumnCount();i++) row.add(r.getString(i));
                    result.add(row);
                }
                return result;
            }
        }
    }
    private static void check(boolean condition,String message) {
        if(!condition) throw new IllegalStateException("FAIL " + message);
        System.out.println("PASS " + (++passed) + " " + message);
    }
    private static String id(String table,String key,String value) throws SQLException {
        var r=rows("SELECT id FROM " + table + " WHERE " + key + "=?",value);
        check(r.size()==1,"新增记录唯一存在："+table+" / "+value);
        return r.get(0).get(0);
    }
    private static void guard() throws SQLException {
        try(Connection c=DBUtil.getConnection()) {
            System.out.println("实际环境：MySQL " + c.getMetaData().getDatabaseProductVersion()
                + " | Java " + System.getProperty("java.version") + " | schema="+c.getCatalog());
            Set<String> found=new TreeSet<>();
            try(ResultSet r=c.getMetaData().getTables(c.getCatalog(),null,"%",new String[]{"TABLE"})) {
                while(r.next()) found.add(r.getString("TABLE_NAME"));
            }
            Set<String> required=Set.of("student","teacher","course","semester","teaching_class","enrollment");
            if(!found.containsAll(required)) throw new IllegalStateException("BLOCKED 正式六表不齐；实际="+found+"。未执行任何写入。");
            Set<String> links=new TreeSet<>();
            try(ResultSet r=c.getMetaData().getImportedKeys(c.getCatalog(),null,"teaching_class")) {
                while(r.next()) links.add(r.getString("FKCOLUMN_NAME")+"->"+r.getString("PKTABLE_NAME"));
            }
            check(links.containsAll(Set.of("course_id->course","teacher_id->teacher","semester_id->semester")),"正式教学班三类外键，排除 A/B 依赖夹具");
            System.out.println("初始行数：");
            for(String table:new TreeSet<>(required)) System.out.println(table+"="+rows("SELECT COUNT(*) FROM "+table));
        }
    }
    public static void main(String[] args) throws Exception {
        guard();
        // Check capacity before any writes. All CRUD writes below go through the formal menus.
        var available=rows("SELECT tc.id FROM teaching_class tc LEFT JOIN enrollment e ON e.teaching_class_id=tc.id AND e.status='ENROLLED' GROUP BY tc.id,tc.capacity HAVING COUNT(e.id)<tc.capacity ORDER BY tc.id LIMIT 1");
        check(!available.isEmpty(),"存在可用教学班");
        String tc=available.get(0).get(0);
        String no=token+"A";
        menu("A 学生新增","1","1",no,"中文验收甲","软件工程","0","0");
        String sid=id("student","student_no",no);
        String output=menu("A 学生按 ID 与专业查询","1","2",sid,"3","软件工程","0","0");
        check(output.contains("中文验收甲"),"学生查询中文正确");
        menu("A 学生修改","1","4",sid,no,"中文验收乙","计算机科学与技术","2",sid,"0","0");
        check(rows("SELECT name,major FROM student WHERE id=?",sid).equals(List.of(List.of("中文验收乙","计算机科学与技术"))),"学生修改后独立 JDBC 中文逐字读回");
        String deleteNo=token+"D";
        menu("A 未关联学生新增","1","1",deleteNo,"待删除验收学生","软件工程","0","0");
        String did=id("student","student_no",deleteNo);
        output=menu("A 学生删除后查询","1","5",did,"2",did,"0","0");
        check(output.contains("删除成功")&&output.contains("学生不存在")&&rows("SELECT id FROM student WHERE id=?",did).isEmpty(),"学生删除及查无记录");
        menu("A 正式菜单选课","1","6",sid,tc,"9",sid,"0","0");
        var enrollment=rows("SELECT id,status,score FROM enrollment WHERE student_id=? AND teaching_class_id=?",sid,tc);
        check(enrollment.size()==1&&"ENROLLED".equals(enrollment.get(0).get(1))&&enrollment.get(0).get(2)==null,"选课已提交且未出成绩");
        String eid=enrollment.get(0).get(0);
        menu("A 退课","1","7",sid,tc,"9",sid,"0","0");
        check(rows("SELECT status FROM enrollment WHERE id=?",eid).equals(List.of(List.of("WITHDRAWN"))),"退课保留原关系");
        menu("A 重新选课","1","6",sid,tc,"9",sid,"0","0");
        check(rows("SELECT id,status FROM enrollment WHERE student_id=? AND teaching_class_id=?",sid,tc).equals(List.of(List.of(eid,"ENROLLED"))),"重选复用原选课 ID，未重复插入");
        menu("A 录入成绩","1","8",sid,tc,"88.50","10",sid,"0","0");
        check(new BigDecimal(rows("SELECT score FROM enrollment WHERE id=?",eid).get(0).get(0)).compareTo(new BigDecimal("88.50"))==0,"录入 88.50 已提交");
        output=menu("A 修改成绩及成绩单","1","8",sid,tc,"92.75","10",sid,"0","0");
        var transcript=rows("SELECT s.student_no,s.name,tc.class_code,c.name,c.credits,e.status,e.score FROM student s JOIN enrollment e ON e.student_id=s.id JOIN teaching_class tc ON tc.id=e.teaching_class_id JOIN course c ON c.id=tc.course_id WHERE s.id=? AND e.status='ENROLLED' AND e.score IS NOT NULL",sid);
        check(transcript.size()==1,"独立 SQL 成绩单仅一行");
        for(String field:transcript.get(0)) check(output.contains(field),"成绩单字段与独立四表 SQL 一致："+field);
        check(transcript.get(0).get(6).equals("92.75")&&!output.contains("score=88.50"),"改分后成绩单显示 92.75");
        output=menu("A 成绩约束与历史删除保护","1","7",sid,tc,"8",sid,tc,"101","5",sid,"10",sid,"0","0");
        check(output.contains("不能删除")&&rows("SELECT status,score FROM enrollment WHERE id=?",eid).equals(List.of(List.of("ENROLLED","92.75"))),"已出分退课、越界成绩、关联删除均未改变原记录");
        String tno=token+"T";
        menu("B 教师新增","2","1",tno,"教师验收甲","0","0");
        String tid=id("teacher","teacher_no",tno);
        output=menu("B 教师查询与修改","2","2",tid,"4",tid,tno,"教师验收乙","2",tid,"0","0");
        check(output.contains("教师验收甲")&&output.contains("教师验收乙")&&rows("SELECT name FROM teacher WHERE id=?",tid).equals(List.of(List.of("教师验收乙"))),"教师查询及更新后独立读回");
        output=menu("B 教师删除及复查","2","5",tid,"2",tid,"0","0");
        check(output.contains("删除成功")&&output.contains("教师不存在")&&rows("SELECT id FROM teacher WHERE id=?",tid).isEmpty(),"教师删除后查无记录");
        String code=token+"C";
        menu("B 课程新增","2","6",code,"课程验收甲","2.0","0","0");
        String cid=id("course","course_code",code);
        output=menu("B 课程查询与修改","2","7",cid,"9",cid,code,"课程验收乙","3.5","7",cid,"0","0");
        check(output.contains("课程验收甲")&&output.contains("课程验收乙")&&rows("SELECT name,credits FROM course WHERE id=?",cid).equals(List.of(List.of("课程验收乙","3.5"))),"课程查询及名称学分修改后独立读回");
        output=menu("B 课程删除及复查","2","10",cid,"7",cid,"0","0");
        check(output.contains("删除成功")&&output.contains("课程不存在")&&rows("SELECT id FROM course WHERE id=?",cid).isEmpty(),"课程删除后查无记录");
        System.out.println("RESULT "+passed+" checks passed. 保留演示学生="+sid+" / 学号="+no+" / 教学班="+tc+" / 选课="+eid+" / 成绩=92.75");
        System.out.println("本人真实键盘中文输入及运行截图：仍须单独完成，不以自动 Scanner 输入代替。");
    }
}
