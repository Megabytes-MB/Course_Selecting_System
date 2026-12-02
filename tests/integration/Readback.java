import edu.project.common.DBUtil;
import java.sql.*;
import java.util.*;
import java.util.stream.Collectors;

/** Read-only evidence: exact Chinese text and optional independently joined transcript. */
public class Readback {
    public static void main(String[] args) throws Exception {
        if(args.length<3) throw new IllegalArgumentException("studentNo expectedName expectedMajor [classId score]");
        try(Connection c=DBUtil.getConnection(); PreparedStatement p=c.prepareStatement("SELECT id,name,major FROM student WHERE student_no=?")) {
            p.setString(1,args[0]);
            long id;
            try(ResultSet r=p.executeQuery()) {
                if(!r.next()) throw new IllegalStateException("Student not found");
                id=r.getLong(1);
                for(int i=1;i<=2;i++) {
                    String actual=r.getString(i+1);
                    if(!actual.equals(args[i])) throw new IllegalStateException("Exact Unicode comparison failed for column "+(i+1));
                    System.out.println("PASS exact text="+actual+" codepoints="+actual.codePoints().mapToObj(n->String.format("U+%04X",n)).collect(Collectors.joining(" ")));
                }
                if(r.next()) throw new IllegalStateException("Duplicate student number");
            }
            System.out.println("studentId="+id+" studentNo="+args[0]);
            if(args.length==5) {
                try(PreparedStatement q=c.prepareStatement("SELECT e.id,s.student_no,s.name,tc.class_code,co.name,co.credits,e.status,e.score FROM student s JOIN enrollment e ON e.student_id=s.id JOIN teaching_class tc ON tc.id=e.teaching_class_id JOIN course co ON co.id=tc.course_id WHERE s.id=? AND tc.id=? AND e.status='ENROLLED' AND e.score IS NOT NULL")) {
                    q.setLong(1,id);q.setLong(2,Long.parseLong(args[3]));
                    try(ResultSet r=q.executeQuery()) {
                        if(!r.next()) throw new IllegalStateException("Transcript not found");
                        for(int i=1;i<=8;i++) System.out.println(r.getMetaData().getColumnLabel(i)+"="+r.getString(i));
                        if(!r.getString(8).equals(args[4])) throw new IllegalStateException("Score mismatch");
                        if(r.next()) throw new IllegalStateException("Duplicate enrollment");
                        System.out.println("PASS independent committed transcript");
                    }
                }
            }
        }
    }
}
