package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.model.BookDto;
import mx.edu.utez.libronfc.model.BookInput;
import mx.edu.utez.libronfc.model.LoanDto;
import mx.edu.utez.libronfc.model.LoginRequest;
import mx.edu.utez.libronfc.model.LoginResponse;
import mx.edu.utez.libronfc.model.ReturnRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class LibraryStore {
    private static final long LOAN_DAYS_MILLIS = 14L * 24 * 60 * 60 * 1000;
    private static final String BOOK_COLUMNS = "id, title, author, category, tag_payload, available, borrower_id, due_at_millis";
    private static final String LOAN_COLUMNS = "id, book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis, returned_at_millis";

    private final JdbcTemplate jdbc;

    public LibraryStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void initializeDemoData() {
        List<String> markers = jdbc.query(
                "SELECT metadata_value FROM app_metadata WHERE metadata_key = ?",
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

    public LoginResponse login(LoginRequest request, String authenticatedUser, String authenticatedRole) {
        if (request == null || request.identifier() == null || request.identifier().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe una matrícula o usuario.");
        }
        String role = authenticatedRole == null ? "" : authenticatedRole.trim().toUpperCase(Locale.ROOT);
        if ((!role.equals("STUDENT") && !role.equals("ADMIN"))
                || !request.identifier().trim().equalsIgnoreCase(authenticatedUser)
                || request.role() == null
                || !role.equals(request.role().trim().toUpperCase(Locale.ROOT))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La identidad o el rol no coinciden con la cuenta autenticada.");
        }
        return new LoginResponse(authenticatedUser, role, true);
    }

    public List<BookDto> listBooks() {
        return jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books ORDER BY id", this::mapBook);
    }

    public BookDto getBook(long id) {
        return requireBook(id);
    }

    @Transactional
    public BookDto addBook(BookInput input) {
        if (input == null || blank(input.title()) || blank(input.author()) || blank(input.category())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título, autor y categoría son obligatorios.");
        }
        long id = insertGenerated(
                "INSERT INTO books (title, author, category, available) VALUES (?, ?, ?, TRUE)",
                statement -> {
                    statement.setString(1, input.title().trim());
                    statement.setString(2, input.author().trim());
                    statement.setString(3, input.category().trim());
                });
        return requireBook(id);
    }

    @Transactional
    public BookDto bindTag(long bookId, String payload) {
        requireBookForUpdate(bookId);
        String expectedPayload = "LIBRO:" + bookId;
        if (!expectedPayload.equals(payload)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La etiqueta debe contener " + expectedPayload + ".");
        }
        try {
            jdbc.update("UPDATE books SET tag_payload = ? WHERE id = ?", payload, bookId);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La etiqueta NFC ya está vinculada a otro libro.", ex);
        }
        return requireBook(bookId);
    }

    @Transactional
    public void deleteBook(long id) {
        requireBookForUpdate(id);
        Integer activeLoans = jdbc.queryForObject(
                "SELECT COUNT(*) FROM loans WHERE book_id = ? AND returned_at_millis IS NULL", Integer.class, id);
        if (activeLoans != null && activeLoans > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar un libro con préstamo activo.");
        }
        jdbc.update("DELETE FROM books WHERE id = ?", id);
    }

    @Transactional
    public LoanDto borrow(long bookId, String borrowerId) {
        if (blank(borrowerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La matrícula es obligatoria.");
        }
        BookDto book = requireBookForUpdate(bookId);
        if (!book.available()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El libro ya está prestado.");
        }
        String normalizedBorrower = borrowerId.trim();
        long now = System.currentTimeMillis();
        long dueAt = now + LOAN_DAYS_MILLIS;
        jdbc.update("UPDATE books SET available = FALSE, borrower_id = ?, due_at_millis = ? WHERE id = ?",
                normalizedBorrower, dueAt, bookId);
        long loanId = insertGenerated(
                "INSERT INTO loans (book_id, book_title, author, borrower_id, borrowed_at_millis, due_at_millis) VALUES (?, ?, ?, ?, ?, ?)",
                statement -> {
                    statement.setLong(1, book.id());
                    statement.setString(2, book.title());
                    statement.setString(3, book.author());
                    statement.setString(4, normalizedBorrower);
                    statement.setLong(5, now);
                    statement.setLong(6, dueAt);
                });
        return requireLoan(loanId);
    }

    @Transactional
    public LoanDto returnBook(long bookId, String authenticatedUser, boolean isAdmin) {
        BookDto book = requireBookForUpdate(bookId);
        if (book.available()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El libro ya está disponible.");
        }
        List<LoanDto> activeLoans = jdbc.query(
                "SELECT " + LOAN_COLUMNS + " FROM loans WHERE book_id = ? AND returned_at_millis IS NULL FOR UPDATE",
                this::mapLoan, bookId);
        if (activeLoans.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No existe un préstamo activo para este libro.");
        }
        LoanDto activeLoan = activeLoans.get(0);
        if (!isAdmin && !activeLoan.borrowerId().equalsIgnoreCase(authenticatedUser.trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este préstamo no corresponde a tu cuenta.");
        }
        long returnedAt = System.currentTimeMillis();
        jdbc.update("UPDATE loans SET returned_at_millis = ? WHERE id = ?", returnedAt, activeLoan.id());
        jdbc.update("UPDATE books SET available = TRUE, borrower_id = NULL, due_at_millis = NULL WHERE id = ?", book.id());
        return requireLoan(activeLoan.id());
    }

    public List<LoanDto> listLoans(String borrowerId) {
        if (blank(borrowerId)) {
            return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans ORDER BY borrowed_at_millis DESC", this::mapLoan);
        }
        return jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE LOWER(borrower_id) = LOWER(?) ORDER BY borrowed_at_millis DESC",
                this::mapLoan, borrowerId.trim());
    }

    private BookDto requireBook(long id) {
        List<BookDto> books = jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books WHERE id = ?", this::mapBook, id);
        if (books.isEmpty()) throw notFoundBook(id);
        return books.get(0);
    }

    private BookDto requireBookForUpdate(long id) {
        List<BookDto> books = jdbc.query("SELECT " + BOOK_COLUMNS + " FROM books WHERE id = ? FOR UPDATE", this::mapBook, id);
        if (books.isEmpty()) throw notFoundBook(id);
        return books.get(0);
    }

    private LoanDto requireLoan(long id) {
        List<LoanDto> loans = jdbc.query("SELECT " + LOAN_COLUMNS + " FROM loans WHERE id = ?", this::mapLoan, id);
        if (loans.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el préstamo " + id + ".");
        }
        return loans.get(0);
    }

    private long insertGenerated(String sql, StatementBinder binder) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.bind(statement);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return Objects.requireNonNull(key, "La base de datos no devolvió el ID generado.").longValue();
    }

    private BookDto mapBook(ResultSet rs, int rowNum) throws SQLException {
        long dueAtValue = rs.getLong("due_at_millis");
        Long dueAt = rs.wasNull() ? null : dueAtValue;
        return new BookDto(
                rs.getLong("id"), rs.getString("title"), rs.getString("author"), rs.getString("category"),
                rs.getString("tag_payload"), rs.getBoolean("available"), rs.getString("borrower_id"), dueAt);
    }

    private LoanDto mapLoan(ResultSet rs, int rowNum) throws SQLException {
        long returnedAtValue = rs.getLong("returned_at_millis");
        Long returnedAt = rs.wasNull() ? null : returnedAtValue;
        return new LoanDto(
                rs.getLong("id"), rs.getLong("book_id"), rs.getString("book_title"), rs.getString("author"),
                rs.getString("borrower_id"), rs.getLong("borrowed_at_millis"), rs.getLong("due_at_millis"), returnedAt);
    }

    private ResponseStatusException notFoundBook(long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el libro " + id + ".");
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
