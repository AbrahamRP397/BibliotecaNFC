package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.dto.BookDto;
import mx.edu.utez.libronfc.dto.BookInput;
import mx.edu.utez.libronfc.dto.BookImage;
import mx.edu.utez.libronfc.dto.LoanDto;
import mx.edu.utez.libronfc.dto.LoginRequest;
import mx.edu.utez.libronfc.dto.LoginResponse;
import mx.edu.utez.libronfc.repository.LibraryRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

@Service
public class LibraryService {
    private static final long LOAN_DAYS_MILLIS = 14L * 24 * 60 * 60 * 1000;
    private static final long MAX_BOOK_IMAGE_BYTES = 2L * 1024 * 1024;
    private final LibraryRepository repository;

    public LibraryService(LibraryRepository repository) {
        this.repository = repository;
    }

    public void initializeDemoData() {
        repository.initializeDemoData();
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
        return repository.findBooks();
    }

    public BookDto getBook(long id) {
        return repository.findBook(id).orElseThrow(() -> notFoundBook(id));
    }

    @Transactional
    public BookDto saveBookImage(long id, MultipartFile file) {
        BookDto book = getBook(id);
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una imagen JPEG o PNG.");
        }
        if (file.getSize() > MAX_BOOK_IMAGE_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "La imagen no debe exceder 2 MB.");
        }
        String contentType = normalizeImageContentType(file.getContentType());
        if (!"image/jpeg".equals(contentType) && !"image/png".equals(contentType)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Solo se aceptan imágenes JPEG o PNG.");
        }
        byte[] imageData;
        try {
            imageData = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen enviada.", ex);
        }
        String detectedType = detectImageContentType(imageData);
        if (!contentType.equals(detectedType) || !isDecodableImage(imageData)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El contenido del archivo no es una imagen JPEG o PNG válida.");
        }
        repository.saveBookImage(id, imageData, contentType);
        return book;
    }

    public BookImage getBookImage(long id) {
        getBook(id);
        return repository.findBookImage(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "El libro " + id + " no tiene una imagen registrada."));
    }

    @Transactional
    public void deleteBookImage(long id) {
        requireBookForUpdate(id);
        repository.deleteBookImage(id);
    }

    @Transactional
    public BookDto addBook(BookInput input) {
        if (input == null || blank(input.title()) || blank(input.author()) || blank(input.category())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título, autor y categoría son obligatorios.");
        }
        return repository.insertBook(input);
    }

    @Transactional
    public BookDto updateBook(long id, BookInput input) {
        if (input == null || blank(input.title()) || blank(input.author()) || blank(input.category())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título, autor y categoría son obligatorios.");
        }
        requireBookForUpdate(id);
        repository.updateBook(id, input);
        return getBook(id);
    }

    @Transactional
    public BookDto bindTag(long bookId, String payload) {
        requireBookForUpdate(bookId);
        String expectedPayload = "LIBRO:" + bookId;
        if (!expectedPayload.equals(payload)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La etiqueta no coincide con el libro seleccionado.");
        }
        try {
            repository.setBookTag(bookId, payload);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta etiqueta ya está asignada a otro libro.", ex);
        }
        return getBook(bookId);
    }

    @Transactional
    public void deleteBook(long id) {
        requireBookForUpdate(id);
        if (repository.countActiveLoans(id) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede quitar un libro mientras esté prestado.");
        }
        repository.deleteBook(id);
    }

    @Transactional
    public LoanDto borrow(long bookId, String borrowerId) {
        if (blank(borrowerId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La matrícula es obligatoria.");
        String normalizedBorrower = borrowerId.trim();
        repository.findOverdueActiveLoan(normalizedBorrower, System.currentTimeMillis()).ifPresent(overdue -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Tienes un préstamo vencido («" + overdue.bookTitle() + "»). Devuélvelo para poder solicitar otro libro.");
        });
        BookDto book = requireBookForUpdate(bookId);
        if (!book.available()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Este libro ya está prestado.");
        long now = System.currentTimeMillis();
        long dueAt = now + LOAN_DAYS_MILLIS;
        long loanId = repository.insertLoan(book, normalizedBorrower, now, dueAt);
        repository.markBookBorrowed(bookId, normalizedBorrower, dueAt);
        return repository.findLoan(loanId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el préstamo."));
    }

    @Transactional
    public LoanDto returnBook(long bookId, String authenticatedUser) {
        BookDto book = requireBookForUpdate(bookId);
        if (book.available()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Este libro ya está disponible.");
        LoanDto activeLoan = repository.findActiveLoan(bookId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No hay un préstamo activo para este libro."));
        if (!activeLoan.borrowerId().equalsIgnoreCase(authenticatedUser.trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este préstamo no corresponde a tu cuenta.");
        }
        repository.markReturned(activeLoan.id(), book.id(), System.currentTimeMillis());
        return repository.findLoan(activeLoan.id()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el préstamo."));
    }

    public List<LoanDto> listLoans(String borrowerId) {
        return repository.findLoans(borrowerId);
    }

    private BookDto requireBookForUpdate(long id) {
        return repository.lockBook(id).orElseThrow(() -> notFoundBook(id));
    }

    private ResponseStatusException notFoundBook(long id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el libro " + id + ".");
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String normalizeImageContentType(String contentType) {
        if (contentType == null) return "";
        return contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
    }

    private String detectImageContentType(byte[] bytes) {
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e
                && bytes[3] == 0x47 && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a) {
            return "image/png";
        }
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) {
            return "image/jpeg";
        }
        return "";
    }

    private boolean isDecodableImage(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes)) != null;
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }
}
