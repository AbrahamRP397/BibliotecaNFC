package mx.edu.utez.libronfc.repository;

import mx.edu.utez.libronfc.dto.BookDto;
import mx.edu.utez.libronfc.dto.BookImage;
import mx.edu.utez.libronfc.dto.BookInput;
import mx.edu.utez.libronfc.dto.CopyDto;
import mx.edu.utez.libronfc.dto.LoanDto;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class LibraryRepository {
    private static final String BOOK_COLUMNS = "b.id, b.title, b.author, b.category, "
            + "(SELECT COUNT(*) FROM book_copies c WHERE c.book_id = b.id AND c.retired = FALSE) AS total_copies, "
            + "(SELECT COUNT(*) FROM book_copies c WHERE c.book_id = b.id AND c.retired = FALSE AND c.available = TRUE) AS available_copies, "
            + "(SELECT c.borrower_id FROM book_copies c WHERE c.book_id = b.id AND c.retired = FALSE AND c.available = FALSE ORDER BY c.id LIMIT 1) AS borrower_id, "
            + "(SELECT c.due_at_millis FROM book_copies c WHERE c.book_id = b.id AND c.retired = FALSE AND c.available = FALSE ORDER BY c.id LIMIT 1) AS due_at_millis";
    private static final String LOAN_COLUMNS = "l.id, l.copy_id, l.book_id, l.book_title, l.author, l.borrower_id, l.borrowed_at_millis, l.due_at_millis, l.returned_at_millis, l.returned_by, l.condition_status, l.observations";
    private static final String COPY_COLUMNS = "c.id AS copy_id, c.book_id, b.title AS book_title, b.author, b.category, c.tag_payload, c.available, c.borrower_id, c.due_at_millis, c.retired";

    private final JdbcTemplate jdbc;

    public LibraryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public void initializeDemoData() {
        List<String> markers = jdbc.query("SELECT metadata_value FROM app_metadata WHERE metadata_key = ?",
                (rs, rowNum) -> rs.getString(1), "demo_seeded");
        if (!markers.isEmpty()) return;
        Long bookCount = jdbc.queryForObject("SELECT COUNT(*) FROM books WHERE retired = FALSE", Long.class);
        if (bookCount != null && bookCount == 0) {
            long now = System.currentTimeMillis();
            long dueAt = now + 3L * 24 * 60 * 60 * 1000;
            long clean = insertDemoBook("Clean Code", "Robert C. Martin", "Desarrollo", true, null, null);
            long complete = insertDemoBook("Code Complete", "Steve McConnell", "Desarrollo", false, "A2026001", dueAt);
            insertDemoBook("Introduction to Algorithms", "Thomas H. Cormen", "Algoritmos", true, null, null);
            insertDemoBook("Kotlin in Action", "Dmitry Jemerov", "Programación", true, null, null);
            long copyId = firstCopyId(complete);
            jdbc.update("INSERT INTO loans (copy_id, book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    copyId, complete, "Code Complete", "Steve McConnell", "A2026001", dueAt - 11L * 24 * 60 * 60 * 1000, dueAt);
        } else {
            // Seguridad para datos importados/manuales agregados después de migrar.
            jdbc.update("INSERT INTO book_copies (book_id, available, borrower_id, due_at_millis) "
                            + "SELECT b.id, b.available, b.borrower_id, b.due_at_millis FROM books b "
                            + "WHERE b.retired = FALSE AND NOT EXISTS (SELECT 1 FROM book_copies c WHERE c.book_id = b.id)");
        }
        jdbc.update("INSERT INTO app_metadata (metadata_key, metadata_value) VALUES (?, ?)", "demo_seeded", "true");
    }

    private long insertDemoBook(String title, String author, String category, boolean available, String borrower, Long dueAt) {
        long id = insertGenerated("INSERT INTO books (title, author, category, available, borrower_id, due_at_millis) VALUES (?, ?, ?, ?, ?, ?)", statement -> {
            statement.setString(1, title); statement.setString(2, author); statement.setString(3, category);
            statement.setBoolean(4, available); statement.setString(5, borrower);
            if (dueAt == null) statement.setNull(6, java.sql.Types.BIGINT); else statement.setLong(6, dueAt);
        });
        jdbc.update("INSERT INTO book_copies (book_id, available, borrower_id, due_at_millis) VALUES (?, ?, ?, ?)", id, available, borrower, dueAt);
        return id;
    }

    private long firstCopyId(long bookId) {
        return jdbc.queryForObject("SELECT id FROM book_copies WHERE book_id = ? ORDER BY id LIMIT 1", Long.class, bookId);
    }

    public List<BookDto> findBooks() {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books b WHERE b.retired = FALSE ORDER BY b.id", this::mapBook);
    }

    public Optional<BookDto> findBook(long id) {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books b WHERE b.id = ? AND b.retired = FALSE", this::mapBook, id).stream().findFirst();
    }

    public Optional<BookDto> lockBook(long id) {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books b WHERE b.id = ? AND b.retired = FALSE FOR UPDATE", this::mapBook, id).stream().findFirst();
    }

    public BookDto insertBook(BookInput input) {
        long id = insertGenerated("INSERT INTO books (title, author, category, available) VALUES (?, ?, ?, TRUE)", statement -> {
            statement.setString(1, input.title().trim()); statement.setString(2, input.author().trim()); statement.setString(3, input.category().trim());
        });
        jdbc.update("INSERT INTO book_copies (book_id, available) VALUES (?, TRUE)", id);
        return findBook(id).orElseThrow();
    }

    public void updateBook(long id, BookInput input) {
        jdbc.update("UPDATE books SET title = ?, author = ?, category = ? WHERE id = ?",
                input.title().trim(), input.author().trim(), input.category().trim(), id);
    }

    public long addCopy(long bookId) {
        return insertGenerated("INSERT INTO book_copies (book_id, available) VALUES (?, TRUE)", statement -> statement.setLong(1, bookId));
    }

    public List<CopyDto> findCopies(long bookId) {
        return jdbc.query("SELECT " + COPY_COLUMNS + " FROM book_copies c JOIN books b ON b.id = c.book_id WHERE c.book_id = ? ORDER BY c.id", this::mapCopy, bookId);
    }

    public Optional<CopyDto> findCopy(long copyId) {
        return jdbc.query("SELECT " + COPY_COLUMNS + " FROM book_copies c JOIN books b ON b.id = c.book_id WHERE c.id = ?", this::mapCopy, copyId).stream().findFirst();
    }

    public Optional<CopyDto> lockCopy(long copyId) {
        return jdbc.query("SELECT " + COPY_COLUMNS + " FROM book_copies c JOIN books b ON b.id = c.book_id WHERE c.id = ? AND c.retired = FALSE AND b.retired = FALSE FOR UPDATE", this::mapCopy, copyId).stream().findFirst();
    }

    public Optional<CopyDto> findCopyByTag(String payload) {
        return jdbc.query("SELECT " + COPY_COLUMNS + " FROM book_copies c JOIN books b ON b.id = c.book_id WHERE c.tag_payload = ? AND c.retired = FALSE AND b.retired = FALSE", this::mapCopy, payload).stream().findFirst();
    }

    public Optional<CopyDto> findCopyForBook(long bookId) {
        return jdbc.query("SELECT " + COPY_COLUMNS + " FROM book_copies c JOIN books b ON b.id = c.book_id WHERE c.book_id = ? AND c.retired = FALSE ORDER BY c.id LIMIT 1", this::mapCopy, bookId).stream().findFirst();
    }

    public Optional<CopyDto> findCopyForBookLegacy(long bookId) { return findCopyForBook(bookId); }

    public void setCopyTag(long copyId, String payload) { jdbc.update("UPDATE book_copies SET tag_payload = ? WHERE id = ?", payload, copyId); }

    public void deleteOrRetireCopy(long copyId) {
        Integer historical = jdbc.queryForObject("SELECT COUNT(*) FROM loans WHERE copy_id = ?", Integer.class, copyId);
        if (historical != null && historical > 0) jdbc.update("UPDATE book_copies SET retired = TRUE WHERE id = ?", copyId);
        else jdbc.update("DELETE FROM book_copies WHERE id = ?", copyId);
    }

    public boolean hasAnyLoans(long bookId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM loans WHERE book_id = ?", Integer.class, bookId);
        return count != null && count > 0;
    }

    public int countActiveLoans(long bookId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM loans WHERE book_id = ? AND returned_at_millis IS NULL", Integer.class, bookId);
        return count == null ? 0 : count;
    }

    public void deleteBook(long id) {
        if (hasAnyLoans(id)) {
            jdbc.update("UPDATE book_copies SET retired = TRUE WHERE book_id = ?", id);
            jdbc.update("UPDATE books SET retired = TRUE WHERE id = ?", id);
        } else {
            jdbc.update("DELETE FROM book_copies WHERE book_id = ?", id);
            jdbc.update("DELETE FROM books WHERE id = ?", id);
        }
    }

    public void saveBookImage(long bookId, byte[] imageData, String contentType) {
        jdbc.update("UPDATE books SET image_data = ?, image_content_type = ? WHERE id = ?", imageData, contentType, bookId);
    }

    public void deleteBookImage(long bookId) { jdbc.update("UPDATE books SET image_data = NULL, image_content_type = NULL WHERE id = ?", bookId); }

    public Optional<BookImage> findBookImage(long bookId) {
        return jdbc.query("SELECT image_data, image_content_type FROM books WHERE id = ? AND image_data IS NOT NULL AND retired = FALSE",
                (rs, rowNum) -> new BookImage(rs.getBytes("image_data"), rs.getString("image_content_type")), bookId).stream().findFirst();
    }

    public long insertLoan(CopyDto copy, String borrowerId, long borrowedAt, long dueAt) {
        return insertGenerated("INSERT INTO loans (copy_id, book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis) VALUES (?, ?, ?, ?, ?, ?, ?)", statement -> {
            statement.setLong(1, copy.copyId()); statement.setLong(2, copy.bookId()); statement.setString(3, copy.bookTitle());
            statement.setString(4, copy.author()); statement.setString(5, borrowerId); statement.setLong(6, borrowedAt); statement.setLong(7, dueAt);
        });
    }

    public void markCopyBorrowed(long copyId, String borrowerId, long dueAt) {
        jdbc.update("UPDATE book_copies SET available = FALSE, borrower_id = ?, due_at_millis = ? WHERE id = ?", borrowerId, dueAt, copyId);
        jdbc.update("UPDATE books SET available = FALSE, borrower_id = ?, due_at_millis = ? WHERE id = ?", borrowerId, dueAt,
                jdbc.queryForObject("SELECT book_id FROM book_copies WHERE id = ?", Long.class, copyId));
    }

    public Optional<LoanDto> findActiveLoanByCopy(long copyId) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l WHERE l.copy_id = ? AND l.returned_at_millis IS NULL FOR UPDATE", this::mapLoan, copyId).stream().findFirst();
    }

    public Optional<LoanDto> findActiveLoan(long bookId) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l WHERE l.book_id = ? AND l.returned_at_millis IS NULL ORDER BY l.borrowed_at_millis DESC LIMIT 1 FOR UPDATE", this::mapLoan, bookId).stream().findFirst();
    }

    public Optional<LoanDto> findOverdueActiveLoan(String borrowerId, long nowMillis) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l WHERE LOWER(l.borrower_id) = LOWER(?) AND l.returned_at_millis IS NULL AND l.due_at_millis <= ? ORDER BY l.due_at_millis ASC LIMIT 1",
                this::mapLoan, borrowerId.trim(), nowMillis).stream().findFirst();
    }

    public Optional<LoanDto> findLoan(long id) { return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l WHERE l.id = ?", this::mapLoan, id).stream().findFirst(); }

    public void markReturned(long loanId, long copyId, long returnedAt, String returnedBy, String conditionStatus, String observations) {
        jdbc.update("UPDATE loans SET returned_at_millis = ?, returned_by = ?, condition_status = ?, observations = ? WHERE id = ?",
                returnedAt, returnedBy, conditionStatus, observations, loanId);
        jdbc.update("UPDATE book_copies SET available = TRUE, borrower_id = NULL, due_at_millis = NULL WHERE id = ?", copyId);
        Long bookId = jdbc.queryForObject("SELECT book_id FROM book_copies WHERE id = ?", Long.class, copyId);
        jdbc.update("UPDATE books SET available = CASE WHEN EXISTS (SELECT 1 FROM book_copies c WHERE c.book_id = ? AND c.retired = FALSE AND c.available = FALSE) THEN FALSE ELSE TRUE END, borrower_id = NULL, due_at_millis = NULL WHERE id = ?", bookId, bookId);
    }

    public List<LoanDto> findLoans(String borrowerId) {
        if (borrowerId == null || borrowerId.isBlank()) return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l ORDER BY l.borrowed_at_millis DESC", this::mapLoan);
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans l WHERE LOWER(l.borrower_id) = LOWER(?) ORDER BY l.borrowed_at_millis DESC", this::mapLoan, borrowerId.trim());
    }

    private long insertGenerated(String sql, StatementBinder binder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> { PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS); binder.bind(statement); return statement; }, keyHolder);
        Number key = keyHolder.getKey();
        return Objects.requireNonNull(key, "La base de datos no devolvió el identificador generado.").longValue();
    }

    private BookDto mapBook(ResultSet rs, int rowNum) throws SQLException {
        long dueValue = rs.getLong("due_at_millis"); Long dueAt = rs.wasNull() ? null : dueValue;
        int total = rs.getInt("total_copies"), available = rs.getInt("available_copies");
        return new BookDto(rs.getLong("id"), rs.getString("title"), rs.getString("author"), rs.getString("category"), null,
                available > 0, rs.getString("borrower_id"), dueAt, total, available);
    }

    private CopyDto mapCopy(ResultSet rs, int rowNum) throws SQLException {
        long dueValue = rs.getLong("due_at_millis"); Long dueAt = rs.wasNull() ? null : dueValue;
        return new CopyDto(rs.getLong("copy_id"), rs.getLong("book_id"), rs.getString("book_title"), rs.getString("author"),
                rs.getString("category"), rs.getString("tag_payload"), rs.getBoolean("available"), rs.getString("borrower_id"), dueAt, rs.getBoolean("retired"));
    }

    private LoanDto mapLoan(ResultSet rs, int rowNum) throws SQLException {
        long returnedValue = rs.getLong("returned_at_millis"); Long returnedAt = rs.wasNull() ? null : returnedValue;
        return new LoanDto(rs.getLong("id"), rs.getLong("copy_id"), rs.getLong("book_id"), rs.getString("book_title"), rs.getString("author"),
                rs.getString("borrower_id"), rs.getLong("borrowed_at_millis"), rs.getLong("due_at_millis"), returnedAt,
                rs.getString("returned_by"), rs.getString("condition_status"), rs.getString("observations"));
    }

    @FunctionalInterface private interface StatementBinder { void bind(PreparedStatement statement) throws SQLException; }
}
