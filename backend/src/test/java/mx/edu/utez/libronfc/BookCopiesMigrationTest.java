package mx.edu.utez.libronfc;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BookCopiesMigrationTest {
    @Test
    void v5BackfillsOneCopyPerLegacyBookAndAssociatesLoansWithoutChangingSnapshots() {
        String url = "jdbc:h2:mem:migration_" + UUID.randomUUID().toString().replace("-", "") + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url, "sa", "");
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .placeholders(Map.of("book_image_blob_type", "BLOB"))
                .target(MigrationVersion.fromVersion("4")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT INTO books (title, author, category, tag_payload, available, borrower_id, due_at_millis) VALUES (?, ?, ?, ?, ?, ?, ?)",
                "Título duplicado", "Autora", "Historia", "NFC-LEGACY-1", false, "S-LEGACY", 123456789L);
        jdbc.update("INSERT INTO books (title, author, category, available) VALUES (?, ?, ?, TRUE)",
                "Título duplicado", "Autora", "Historia");
        jdbc.update("INSERT INTO loans (book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis, returned_at_millis, returned_by) VALUES (1, ?, ?, ?, ?, ?, ?, ?)",
                "Título histórico", "Autor snapshot", "S-LEGACY", 100L, 200L, 250L, "LIB-LEGACY");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .placeholders(Map.of("book_image_blob_type", "BLOB")).load().migrate();

        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM book_copies", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM book_copies WHERE book_id = 1 AND tag_payload = 'NFC-LEGACY-1' AND available = FALSE AND borrower_id = 'S-LEGACY' AND due_at_millis = 123456789", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM book_copies WHERE book_id = 2 AND available = TRUE", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM loans l JOIN book_copies c ON c.id = l.copy_id WHERE l.book_id = 1 AND c.book_id = 1 AND l.book_title = 'Título histórico' AND l.author = 'Autor snapshot' AND l.borrower_id = 'S-LEGACY' AND l.borrowed_at_millis = 100 AND l.due_at_millis = 200 AND l.returned_at_millis = 250 AND l.returned_by = 'LIB-LEGACY'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM loans WHERE condition_status IS NULL AND observations IS NULL", Integer.class));
        Long copyId = jdbc.queryForObject("SELECT copy_id FROM loans WHERE book_id = 1", Long.class);
        assertNotNull(copyId);
        assertEquals(1L, jdbc.queryForObject("SELECT book_id FROM book_copies WHERE id = ?", Long.class, copyId));
        assertEquals("NFC-LEGACY-1", jdbc.queryForObject("SELECT tag_payload FROM books WHERE id = 1", String.class));
    }
}
