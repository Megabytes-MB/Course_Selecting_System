package edu.project.teaching.dao;

import edu.project.teaching.model.Semester;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class SemesterDAO {
    private static final String SELECT = "SELECT id, name, start_date, end_date FROM semester";

    private static Semester read(ResultSet rows) throws SQLException {
        return new Semester(rows.getLong("id"), rows.getString("name"),
                rows.getDate("start_date").toLocalDate(), rows.getDate("end_date").toLocalDate());
    }

    public Optional<Semester> find(Connection db, long id) throws SQLException {
        try (PreparedStatement query = db.prepareStatement(SELECT + " WHERE id = ?")) {
            query.setLong(1, id);
            try (ResultSet rows = query.executeQuery()) {
                return rows.next() ? Optional.of(read(rows)) : Optional.empty();
            }
        }
    }

    public List<Semester> list(Connection db) throws SQLException {
        try (PreparedStatement query = db.prepareStatement(SELECT + " ORDER BY start_date, id");
             ResultSet rows = query.executeQuery()) {
            List<Semester> result = new ArrayList<>();
            while (rows.next()) result.add(read(rows));
            return result;
        }
    }

    public long insert(Connection db, String name, LocalDate start, LocalDate end) throws SQLException {
        String sql = "INSERT INTO semester (name, start_date, end_date) VALUES (?, ?, ?)";
        try (PreparedStatement stmt = db.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(stmt, name, start, end);
            if (stmt.executeUpdate() != 1) throw new SQLException("新增学期影响行数异常");
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("未取得学期 ID");
                return keys.getLong(1);
            }
        }
    }

    public boolean update(Connection db, long id, String name, LocalDate start, LocalDate end) throws SQLException {
        String sql = "UPDATE semester SET name = ?, start_date = ?, end_date = ? WHERE id = ?";
        try (PreparedStatement stmt = db.prepareStatement(sql)) {
            bind(stmt, name, start, end);
            stmt.setLong(4, id);
            if (stmt.executeUpdate() == 1) return true;
            // Connector/J with useAffectedRows=true reports zero for an unchanged row.
            return find(db, id).filter(new Semester(id, name, start, end)::equals).isPresent();
        }
    }

    private static void bind(PreparedStatement stmt, String name, LocalDate start, LocalDate end) throws SQLException {
        stmt.setString(1, name);
        stmt.setDate(2, Date.valueOf(start));
        stmt.setDate(3, Date.valueOf(end));
    }

    public boolean delete(Connection db, long id) throws SQLException {
        try (PreparedStatement stmt = db.prepareStatement("DELETE FROM semester WHERE id = ?")) {
            stmt.setLong(1, id);
            return stmt.executeUpdate() == 1;
        }
    }
}
