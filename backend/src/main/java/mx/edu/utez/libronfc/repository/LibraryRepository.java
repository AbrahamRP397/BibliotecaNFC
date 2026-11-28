package mx.edu.utez.libronfc.repository;

import mx.edu.utez.libronfc.dto.BookDto;
import mx.edu.utez.libronfc.dto.BookImage;
import mx.edu.utez.libronfc.dto.BookInput;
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
    private static final String BOOK_COLUMNS = "id, title, author, category, tag_payload, available, borrower_id, due_at_millis";
    private static final String LOAN_COLUMNS = "id, book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis, returned_at_millis";

    private final JdbcTemplate jdbc;

    public LibraryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void initializeDemoData() {
        List<String> markers = jdbc.query("SELECT metadata_value FROM app_metadata WHERE metadata_key = ?",
                (rs, rowNum) -> rs.getString(1), "demo_seeded");
        if (!markers.isEmpty()) return;
        Long bookCount = jdbc.queryForObject("SELECT COUNT(*) FROM books", Long.class);
        if (bookCount != null && bookCount == 0) {
            long now = System.currentTimeMillis();
            long dueAt = now + 3L * 24 * 60 * 60 * 1000;
            jdbc.update("INSERT INTO books (id, title, author, category, available) VALUES (1, ?, ?, ?, TRUE)",
                    "Clean Code", "Robert C. Martin", "Desarrollo");
            jdbc.update("INSERT INTO books (id, title, author, category, available, borrower_id, due_at_millis) VALUES (2, ?, ?, ?, FALSE, ?, ?)",
                    "Code Complete", "Steve McConnell", "Desarrollo", "A2026001", dueAt);
            jdbc.update("INSERT INTO books (id, title, author, category, available) VALUES (3, ?, ?, ?, TRUE)",
                    "Introduction to Algorithms", "Thomas H. Cormen", "Algoritmos");
            jdbc.update("INSERT INTO books (id, title, author, category, available) VALUES (4, ?, ?, ?, TRUE)",
                    "Kotlin in Action", "Dmitry Jemerov", "Programación");
            jdbc.update("INSERT INTO loans (id, book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis) VALUES (1, 2, ?, ?, ?, ?, ?)",
                    "Code Complete", "Steve McConnell", "A2026001", dueAt - 11L * 24 * 60 * 60 * 1000, dueAt);
        }
        jdbc.update("INSERT INTO app_metadata (metadata_key, metadata_value) VALUES (?, ?)", "demo_seeded", "true");
    }

    public List<BookDto> findBooks() {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books ORDER BY id", this::mapBook);
    }

    public Optional<BookDto> findBook(long id) {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books WHERE id = ?", this::mapBook, id).stream().findFirst();
    }

    public Optional<BookDto> lockBook(long id) {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books WHERE id = ? FOR UPDATE", this::mapBook, id).stream().findFirst();
    }

    public BookDto insertBook(BookInput input) {
        long id = insertGenerated("INSERT INTO books (title, author, category, available) VALUES (?, ?, ?, TRUE)", statement -> {
            statement.setString(1, input.title().trim());
            statement.setString(2, input.author().trim());
            statement.setString(3, input.category().trim());
        });
        return findBook(id).orElseThrow();
    }

    public void updateBook(long id, BookInput input) {
        jdbc.update("UPDATE books SET title = ?, author = ?, category = ? WHERE id = ?",
                input.title().trim(), input.author().trim(), input.category().trim(), id);
    }

    public void setBookTag(long bookId, String payload) {
        jdbc.update("UPDATE books SET tag_payload = ? WHERE id = ?", payload, bookId);
    }

    public void saveBookImage(long bookId, byte[] imageData, String contentType) {
        jdbc.update("UPDATE books SET image_data = ?, image_content_type = ? WHERE id = ?",
                imageData, contentType, bookId);
    }

    public void deleteBookImage(long bookId) {
        jdbc.update("UPDATE books SET image_data = NULL, image_content_type = NULL WHERE id = ?", bookId);
    }

    public Optional<BookImage> findBookImage(long bookId) {
        return jdbc.query("SELECT image_data, image_content_type FROM books WHERE id = ? AND image_data IS NOT NULL",
                (rs, rowNum) -> new BookImage(rs.getBytes("image_data"), rs.getString("image_content_type")), bookId)
                .stream().findFirst();
    }

    public int countActiveLoans(long bookId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM loans WHERE book_id = ? AND returned_at_millis IS NULL", Integer.class, bookId);
        return count == null ? 0 : count;
    }

    public void deleteBook(long id) {
        jdbc.update("DELETE FROM books WHERE id = ?", id);
    }

    public long insertLoan(BookDto book, String borrowerId, long borrowedAt, long dueAt) {
        long loanId = insertGenerated(
                "INSERT INTO loans (book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis) VALUES (?, ?, ?, ?, ?, ?)",
                statement -> {
                    statement.setLong(1, book.id());
                    statement.setString(2, book.title());
                    statement.setString(3, book.author());
                    statement.setString(4, borrowerId);
                    statement.setLong(5, borrowedAt);
                    statement.setLong(6, dueAt);
                });
        return loanId;
    }

    public void markBookBorrowed(long bookId, String borrowerId, long dueAt) {
        jdbc.update("UPDATE books SET available = FALSE, borrower_id = ?, due_at_millis = ? WHERE id = ?", borrowerId, dueAt, bookId);
    }

    public Optional<LoanDto> findActiveLoan(long bookId) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE book_id = ? AND returned_at_millis IS NULL FOR UPDATE",
                this::mapLoan, bookId).stream().findFirst();
    }

    public Optional<LoanDto> findOverdueActiveLoan(String borrowerId, long nowMillis) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE LOWER(borrower_id) = LOWER(?) "
                        + "AND returned_at_millis IS NULL AND due_at_millis <= ? ORDER BY due_at_millis ASC LIMIT 1",
                this::mapLoan, borrowerId.trim(), nowMillis).stream().findFirst();
    }

    public Optional<LoanDto> findLoan(long id) {
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE id = ?", this::mapLoan, id).stream().findFirst();
    }

    public void markReturned(long loanId, long bookId, long returnedAt) {
        jdbc.update("UPDATE loans SET returned_at_millis = ? WHERE id = ?", returnedAt, loanId);
        jdbc.update("UPDATE books SET available = TRUE, borrower_id = NULL, due_at_millis = NULL WHERE id = ?", bookId);
    }

    public List<LoanDto> findLoans(String borrowerId) {
        if (borrowerId == null || borrowerId.isBlank()) {
            return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans ORDER BY borrowed_at_millis DESC", this::mapLoan);
        }
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE LOWER(borrower_id) = LOWER(?) ORDER BY borrowed_at_millis DESC",
                this::mapLoan, borrowerId.trim());
    }

    private long insertGenerated(String sql, StatementBinder binder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(statement);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return Objects.requireNonNull(key, "La base de datos no devolvió el identificador generado.").longValue();
    }

    private BookDto mapBook(ResultSet rs, int rowNum) throws SQLException {
        long dueAtValue = rs.getLong("due_at_millis");
        Long dueAt = rs.wasNull() ? null : dueAtValue;
        return new BookDto(rs.getLong("id"), rs.getString("title"), rs.getString("author"), rs.getString("category"),
                rs.getString("tag_payload"), rs.getBoolean("available"), rs.getString("borrower_id"), dueAt);
    }

    private LoanDto mapLoan(ResultSet rs, int rowNum) throws SQLException {
        long returnedAtValue = rs.getLong("returned_at_millis");
        Long returnedAt = rs.wasNull() ? null : returnedAtValue;
        return new LoanDto(rs.getLong("id"), rs.getLong("book_id"), rs.getString("book_title"), rs.getString("author"),
                rs.getString("borrower_id"), rs.getLong("borrowed_at_millis"), rs.getLong("due_at_millis"), returnedAt);
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
