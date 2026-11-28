package mx.edu.utez.libronfc.repository;

import mx.edu.utez.libronfc.dto.StudentDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

@Repository
public class StudentRepository {
    private final JdbcTemplate jdbc;

    public StudentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<StudentDto> findAll(String query) {
        String select = "SELECT s.id, s.matricula, s.full_name, s.active, s.created_at_millis, "
                + "(SELECT COUNT(*) FROM loans l WHERE LOWER(l.borrower_id) = LOWER(s.matricula) "
                + "AND l.returned_at_millis IS NULL) AS active_loan_count FROM students s ";
        if (query == null || query.isBlank()) {
            return jdbc.query(select + "ORDER BY s.full_name", this::mapStudent);
        }
        String filter = "%" + query.trim().toLowerCase() + "%";
        return jdbc.query(select + "WHERE LOWER(s.matricula) LIKE ? OR LOWER(s.full_name) LIKE ? ORDER BY s.full_name",
                this::mapStudent, filter, filter);
    }

    public Optional<StudentDto> findByMatricula(String matricula) {
        List<StudentDto> results = jdbc.query(
                "SELECT s.id, s.matricula, s.full_name, s.active, s.created_at_millis, "
                        + "(SELECT COUNT(*) FROM loans l WHERE LOWER(l.borrower_id) = LOWER(s.matricula) "
                        + "AND l.returned_at_millis IS NULL) AS active_loan_count "
                        + "FROM students s WHERE LOWER(s.matricula) = LOWER(?)",
                this::mapStudent, matricula.trim());
        return results.stream().findFirst();
    }

    public Optional<StudentAccount> findAccount(String matricula) {
        List<StudentAccount> results = jdbc.query(
                "SELECT matricula, password_hash, active FROM students WHERE LOWER(matricula) = LOWER(?)",
                (rs, rowNum) -> new StudentAccount(rs.getString("matricula"), rs.getString("password_hash"), rs.getBoolean("active")),
                matricula.trim());
        return results.stream().findFirst();
    }

    public boolean exists(String matricula) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM students WHERE LOWER(matricula) = LOWER(?)",
                Integer.class, matricula.trim());
        return count != null && count > 0;
    }

    public StudentDto insert(String matricula, String fullName, String passwordHash, long createdAtMillis) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO students (matricula, full_name, password_hash, active, created_at_millis) VALUES (?, ?, ?, TRUE, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, matricula.trim());
            statement.setString(2, fullName.trim());
            statement.setString(3, passwordHash);
            statement.setLong(4, createdAtMillis);
            return statement;
        }, keyHolder);
        return findByMatricula(matricula).orElseThrow();
    }

    public StudentDto update(String matricula, String fullName, boolean active, String newPasswordHash) {
        if (newPasswordHash == null) {
            jdbc.update("UPDATE students SET full_name = ?, active = ? WHERE LOWER(matricula) = LOWER(?)",
                    fullName.trim(), active, matricula.trim());
        } else {
            jdbc.update("UPDATE students SET full_name = ?, active = ?, password_hash = ? WHERE LOWER(matricula) = LOWER(?)",
                    fullName.trim(), active, newPasswordHash, matricula.trim());
        }
        return findByMatricula(matricula).orElseThrow();
    }

    public void insertBootstrapIfMissing(String matricula, String fullName, String passwordHash, long createdAtMillis) {
        if (!exists(matricula)) insert(matricula, fullName, passwordHash, createdAtMillis);
    }

    private StudentDto mapStudent(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new StudentDto(rs.getLong("id"), rs.getString("matricula"), rs.getString("full_name"),
                rs.getBoolean("active"), rs.getInt("active_loan_count"), rs.getLong("created_at_millis"));
    }
}
