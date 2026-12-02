package edu.project.teaching.dao;

import edu.project.teaching.model.ClassCount;
import edu.project.teaching.model.CourseStatistics;
import edu.project.teaching.model.RosterEntry;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class TeachingStatisticsDAO {
    public List<ClassCount> classCounts(Connection db, int minimum) throws SQLException {
        String sql = """
                SELECT tc.id, tc.class_code, COUNT(e.id) AS enrolled
                FROM teaching_class tc
                LEFT JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
                GROUP BY tc.id, tc.class_code
                HAVING COUNT(e.id) >= ?
                ORDER BY enrolled DESC, tc.id
                """;
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            stmt.setInt(1, minimum);
            try (ResultSet rows = stmt.executeQuery()) {
                List<ClassCount> counts = new ArrayList<>();
                while (rows.next()) counts.add(new ClassCount(rows.getLong("id"),
                        rows.getString("class_code"), rows.getLong("enrolled")));
                return counts;
            }
        }
    }

    public List<RosterEntry> roster(Connection db, long classId) throws SQLException {
        String sql = """
                SELECT s.student_no, s.name, e.score
                FROM teaching_class tc
                JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
                JOIN student s ON s.id = e.student_id
                WHERE tc.id = ?
                ORDER BY s.student_no
                """;
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            stmt.setLong(1, classId);
            try (ResultSet rows = stmt.executeQuery()) {
                List<RosterEntry> students = new ArrayList<>();
                while (rows.next()) students.add(new RosterEntry(rows.getString("student_no"),
                        rows.getString("name"), rows.getBigDecimal("score")));
                return students;
            }
        }
    }

    public Optional<CourseStatistics> statistics(Connection db, long semesterId, long courseId) throws SQLException {
        String sql = """
                SELECT s.name AS semester_name, c.name AS course_name,
                       COUNT(e.id) AS enrolled, COUNT(e.score) AS graded,
                       ROUND(AVG(e.score), 2) AS average_score,
                       ROUND(100.0 * SUM(CASE WHEN e.score >= 60 THEN 1 ELSE 0 END)
                             / NULLIF(COUNT(e.score), 0), 2) AS pass_rate
                FROM teaching_class tc
                JOIN semester s ON s.id = tc.semester_id
                JOIN course c ON c.id = tc.course_id
                LEFT JOIN enrollment e ON e.teaching_class_id = tc.id AND e.status = 'ENROLLED'
                WHERE tc.semester_id = ? AND tc.course_id = ?
                GROUP BY s.id, s.name, c.id, c.name
                """;
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            stmt.setLong(1, semesterId);
            stmt.setLong(2, courseId);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) return Optional.empty();
                return Optional.of(new CourseStatistics(rows.getString("semester_name"), rows.getString("course_name"),
                        rows.getLong("enrolled"), rows.getLong("graded"), rows.getBigDecimal("average_score"),
                        rows.getBigDecimal("pass_rate")));
            }
        }
    }
}
