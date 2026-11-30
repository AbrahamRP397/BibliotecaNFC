package mx.edu.utez.libronfc.repository;

import mx.edu.utez.libronfc.dto.StaffDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

@Repository
public class StaffRepository {
    private final JdbcTemplate jdbc;

    public StaffRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<StaffDto> findAll() {
        return jdbc.query("SELECT id, username, full_name, role, active, created_at_millis FROM staff_accounts ORDER BY username",
                (rs, row) -> new StaffDto(rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                        rs.getString("role"), rs.getBoolean("active"), rs.getLong("created_at_millis")));
    }

    public Optional<StaffAccount> findAccount(String username) {
        List<StaffAccount> rows = jdbc.query("SELECT id, username, full_name, password_hash, role, active, created_at_millis " +
                        "FROM staff_accounts WHERE LOWER(username) = LOWER(?)",
                (rs, row) -> new StaffAccount(rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                        rs.getString("password_hash"), rs.getString("role"), rs.getBoolean("active"), rs.getLong("created_at_millis")), username.trim());
        return rows.stream().findFirst();
    }

    public Optional<StaffDto> findByUsername(String username) {
        return findAccount(username).map(a -> new StaffDto(a.id(), a.username(), a.fullName(), a.role(), a.active(), a.createdAtMillis()));
    }

    public boolean exists(String username) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM staff_accounts WHERE LOWER(username) = LOWER(?)", Integer.class, username.trim());
        return count != null && count > 0;
    }

    public long countAdmins() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM staff_accounts WHERE role = 'ADMIN'", Long.class);
        return count == null ? 0 : count;
    }

    public long countRole(String role) {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM staff_accounts WHERE role = ?", Long.class, role);
        return count == null ? 0 : count;
    }

    public long countActiveAdmins() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM staff_accounts WHERE role = 'ADMIN' AND active = TRUE", Long.class);
        return count == null ? 0 : count;
    }

    public StaffDto insert(String username, String fullName, String role, String passwordHash, long createdAtMillis) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO staff_accounts " +
                    "(username, full_name, password_hash, role, active, created_at_millis) VALUES (?, ?, ?, ?, TRUE, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, username);
            statement.setString(2, fullName);
            statement.setString(3, passwordHash);
            statement.setString(4, role);
            statement.setLong(5, createdAtMillis);
            return statement;
        }, keys);
        return findByUsername(username).orElseThrow();
    }

    public StaffDto update(String username, String fullName, boolean active, String passwordHash) {
        if (passwordHash == null) {
            jdbc.update("UPDATE staff_accounts SET full_name = ?, active = ? WHERE LOWER(username) = LOWER(?)", fullName, active, username);
        } else {
            jdbc.update("UPDATE staff_accounts SET full_name = ?, active = ?, password_hash = ? WHERE LOWER(username) = LOWER(?)", fullName, active, passwordHash, username);
        }
        return findByUsername(username).orElseThrow();
    }

    /** Lock active administrator rows to serialize last-admin deactivation checks. */
    public void lockActiveAdmins() {
        jdbc.query("SELECT id FROM staff_accounts WHERE role = 'ADMIN' AND active = TRUE ORDER BY id FOR UPDATE", (rs, row) -> rs.getLong(1));
    }

    public void insertBootstrap(String username, String fullName, String role, String passwordHash, long createdAtMillis) {
        if (!exists(username)) insert(username, fullName, role, passwordHash, createdAtMillis);
    }
}
