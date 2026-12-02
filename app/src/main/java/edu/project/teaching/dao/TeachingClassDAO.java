package edu.project.teaching.dao;

import edu.project.teaching.model.TeachingClass;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class TeachingClassDAO {
    private static final String SELECT = "SELECT id, class_code, course_id, teacher_id, semester_id, capacity FROM teaching_class";

    private static TeachingClass read(ResultSet rows) throws SQLException {
        return new TeachingClass(rows.getLong("id"), rows.getString("class_code"), rows.getLong("course_id"),
                rows.getLong("teacher_id"), rows.getLong("semester_id"), rows.getInt("capacity"));
    }

    public Optional<TeachingClass> find(Connection db, long id) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement(SELECT + " WHERE id = ?")) {
            stmt.setLong(1, id);
            try (ResultSet rows = stmt.executeQuery()) {
                return rows.next() ? Optional.of(read(rows)) : Optional.empty();
            }
        }
    }

    public List<TeachingClass> list(Connection db) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement(SELECT + " ORDER BY id");
             ResultSet rows = stmt.executeQuery()) {
            List<TeachingClass> result = new ArrayList<>();
            while (rows.next()) result.add(read(rows));
            return result;
        }
    }

    public long insert(Connection db, String code, long course, long teacher, long semester, int capacity) throws SQLException {
        String sql = "INSERT INTO teaching_class (class_code, course_id, teacher_id, semester_id, capacity) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindDetails(stmt, code, course, teacher, semester);
            stmt.setInt(5, capacity);
            if (stmt.executeUpdate() != 1) throw new SQLException("新增教学班影响行数异常");
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("未取得教学班 ID");
                return keys.getLong(1);
            }
        }
    }

    public boolean updateDetails(Connection db, long id, String code, long course, long teacher, long semester) throws SQLException {
        String sql = "UPDATE teaching_class SET class_code = ?, course_id = ?, teacher_id = ?, semester_id = ? WHERE id = ?";
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            bindDetails(stmt, code, course, teacher, semester);
            stmt.setLong(5, id);
            if (stmt.executeUpdate() == 1) return true;
            // A repeated edit can report zero changes with Connector/J's useAffectedRows option.
            return find(db, id).filter(row -> row.classCode().equals(code) && row.courseId() == course
                    && row.teacherId() == teacher && row.semesterId() == semester).isPresent();
        }
    }

    private static void bindDetails(PreparedStatement stmt, String code, long course, long teacher, long semester) throws SQLException {
        stmt.setString(1, code);
        stmt.setLong(2, course);
        stmt.setLong(3, teacher);
        stmt.setLong(4, semester);
    }

    public boolean delete(Connection db, long id) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement("DELETE FROM teaching_class WHERE id = ?")) {
            stmt.setLong(1, id);
            return stmt.executeUpdate() == 1;
        }
    }

    public int lockCapacity(Connection db, long id) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement("SELECT capacity FROM teaching_class WHERE id = ? FOR UPDATE")) {
            stmt.setLong(1, id);
            try (ResultSet rows = stmt.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("教学班不存在");
                return rows.getInt(1);
            }
        }
    }

    public long countEnrolled(Connection db, long id) throws SQLException {
        String sql = "SELECT COUNT(*) FROM enrollment WHERE teaching_class_id = ? AND status = 'ENROLLED'";
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            stmt.setLong(1, id);
            try (ResultSet rows = stmt.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    public void setCapacity(Connection db, long id, int capacity) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement("UPDATE teaching_class SET capacity = ? WHERE id = ?")) {
            stmt.setInt(1, capacity);
            stmt.setLong(2, id);
            if (stmt.executeUpdate() != 1) throw new SQLException("调整容量影响行数异常");
        }
    }
}
