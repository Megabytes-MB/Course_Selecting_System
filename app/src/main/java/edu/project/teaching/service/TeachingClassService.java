package edu.project.teaching.service;

import edu.project.common.DBUtil;
import edu.project.teaching.dao.SemesterDAO;
import edu.project.teaching.dao.TeachingClassDAO;
import edu.project.teaching.dao.TeachingStatisticsDAO;
import edu.project.teaching.model.ClassCount;
import edu.project.teaching.model.CourseStatistics;
import edu.project.teaching.model.RosterEntry;
import edu.project.teaching.model.Semester;
import edu.project.teaching.model.TeachingClass;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class TeachingClassService {
    @FunctionalInterface
    public interface ConnectionSource {
        Connection open() throws SQLException;
    }

    private final ConnectionSource connections;
    private final SemesterDAO semesters = new SemesterDAO();
    private final TeachingClassDAO classes = new TeachingClassDAO();
    private final TeachingStatisticsDAO reports = new TeachingStatisticsDAO();

    public TeachingClassService() {
        this(DBUtil::getConnection);
    }

    public TeachingClassService(ConnectionSource connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public long addSemester(String name, LocalDate start, LocalDate end) throws SQLException {
        String cleanName = text(name, "学期名");
        checkDates(start, end);
        try (Connection db = connections.open()) {
            return semesters.insert(db, cleanName, start, end);
        }
    }

    public Optional<Semester> semester(long id) throws SQLException {
        checkId(id);
        try (Connection db = connections.open()) { return semesters.find(db, id); }
    }

    public List<Semester> semesters() throws SQLException {
        try (Connection db = connections.open()) { return semesters.list(db); }
    }

    public boolean updateSemester(long id, String name, LocalDate start, LocalDate end) throws SQLException {
        checkId(id);
        String cleanName = text(name, "学期名");
        checkDates(start, end);
        try (Connection db = connections.open()) {
            return semesters.update(db, id, cleanName, start, end);
        }
    }

    public boolean deleteSemester(long id) throws SQLException {
        checkId(id);
        try (Connection db = connections.open()) { return semesters.delete(db, id); }
    }

    public long addClass(String code, long courseId, long teacherId, long semesterId, int capacity) throws SQLException {
        String cleanCode = classDetails(code, courseId, teacherId, semesterId);
        checkCapacity(capacity);
        try (Connection db = connections.open()) {
            return classes.insert(db, cleanCode, courseId, teacherId, semesterId, capacity);
        }
    }

    public Optional<TeachingClass> teachingClass(long id) throws SQLException {
        checkId(id);
        try (Connection db = connections.open()) { return classes.find(db, id); }
    }

    public List<TeachingClass> classes() throws SQLException {
        try (Connection db = connections.open()) { return classes.list(db); }
    }

    public boolean updateClass(long id, String code, long courseId, long teacherId, long semesterId) throws SQLException {
        checkId(id);
        String cleanCode = classDetails(code, courseId, teacherId, semesterId);
        try (Connection db = connections.open()) {
            return classes.updateDetails(db, id, cleanCode, courseId, teacherId, semesterId);
        }
    }

    public boolean deleteClass(long id) throws SQLException {
        checkId(id);
        try (Connection db = connections.open()) { return classes.delete(db, id); }
    }

    public void adjustCapacity(long classId, int capacity) throws SQLException {
        checkId(classId);
        checkCapacity(capacity);
        try (Connection db = connections.open()) {
            if (!db.getAutoCommit()) throw new SQLException("容量事务需要独立自动提交连接");
            db.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            db.setAutoCommit(false);
            try {
                // A's enrollment service acquires the same class lock before checking seats.
                int current = classes.lockCapacity(db, classId);
                long enrolled = classes.countEnrolled(db, classId);
                if (capacity < enrolled) throw new IllegalArgumentException("新容量不得小于当前已选人数 " + enrolled);
                if (capacity != current) classes.setCapacity(db, classId, capacity);
                db.commit();
            } catch (SQLException | RuntimeException | Error error) {
                try {
                    db.rollback();
                } catch (SQLException | RuntimeException | Error rollbackFailure) {
                    if (rollbackFailure != error) error.addSuppressed(rollbackFailure);
                }
                throw error;
            }
        }
    }

    public List<ClassCount> classCounts(int minimum) throws SQLException {
        if (minimum < 0) throw new IllegalArgumentException("人数阈值必须大于或等于 0");
        try (Connection db = connections.open()) { return reports.classCounts(db, minimum); }
    }

    public List<RosterEntry> roster(long classId) throws SQLException {
        checkId(classId);
        try (Connection db = connections.open()) { return reports.roster(db, classId); }
    }

    public Optional<CourseStatistics> statistics(long semesterId, long courseId) throws SQLException {
        checkId(semesterId);
        checkId(courseId);
        try (Connection db = connections.open()) { return reports.statistics(db, semesterId, courseId); }
    }

    private static String classDetails(String code, long courseId, long teacherId, long semesterId) {
        checkId(courseId);
        checkId(teacherId);
        checkId(semesterId);
        return text(code, "班号");
    }

    private static String text(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + "不能为空");
        String clean = value.strip();
        if (clean.indexOf('\uFFFD') >= 0) throw new IllegalArgumentException(label + "包含无法解码的字符");
        if (clean.codePointCount(0, clean.length()) > 30) throw new IllegalArgumentException(label + "最多 30 个字符");
        return clean;
    }

    private static void checkDates(LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) {
            throw new IllegalArgumentException("起止日期必填，结束日期不能早于开始日期");
        }
    }

    private static void checkId(long id) {
        if (id <= 0) throw new IllegalArgumentException("ID 必须为正整数");
    }

    private static void checkCapacity(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("容量必须为正整数");
    }
}
