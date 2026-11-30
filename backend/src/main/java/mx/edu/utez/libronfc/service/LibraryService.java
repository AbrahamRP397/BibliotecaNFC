package mx.edu.utez.libronfc.service;

import mx.edu.utez.libronfc.dto.BookDto;
import mx.edu.utez.libronfc.dto.BookInput;
import mx.edu.utez.libronfc.dto.BookImage;
import mx.edu.utez.libronfc.dto.CopyDto;
import mx.edu.utez.libronfc.dto.LoanDto;
import mx.edu.utez.libronfc.dto.LoginRequest;
import mx.edu.utez.libronfc.dto.LoginResponse;
import mx.edu.utez.libronfc.repository.LibraryRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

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

    public LibraryService(LibraryRepository repository) { this.repository = repository; }
    public void initializeDemoData() { repository.initializeDemoData(); }

    public LoginResponse login(LoginRequest request, String authenticatedUser, String authenticatedRole) {
        if (request == null || request.identifier() == null || request.identifier().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe una matrícula o usuario.");
        String role = authenticatedRole == null ? "" : authenticatedRole.trim().toUpperCase(Locale.ROOT);
        if ((!role.equals("STUDENT") && !role.equals("ADMIN") && !role.equals("LIBRARIAN")) || !request.identifier().trim().equalsIgnoreCase(authenticatedUser))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La identidad no coincide con la cuenta autenticada.");
        return new LoginResponse(authenticatedUser, role, true);
    }

    public List<BookDto> listBooks() { return repository.findBooks(); }
    public BookDto getBook(long id) { return repository.findBook(id).orElseThrow(() -> notFoundBook(id)); }

    @Transactional
    public BookDto saveBookImage(long id, MultipartFile file) {
        BookDto book = getBook(id);
        if (file == null || file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una imagen JPEG o PNG.");
        if (file.getSize() > MAX_BOOK_IMAGE_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "La imagen no debe exceder 2 MB.");
        String contentType = normalizeImageContentType(file.getContentType());
        if (!"image/jpeg".equals(contentType) && !"image/png".equals(contentType)) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Solo se aceptan imágenes JPEG o PNG.");
        byte[] imageData;
        try { imageData = file.getBytes(); } catch (IOException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen enviada.", ex); }
        if (!contentType.equals(detectImageContentType(imageData)) || !isDecodableImage(imageData)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El contenido del archivo no es una imagen JPEG o PNG válida.");
        repository.saveBookImage(id, imageData, contentType);
        return book;
    }

    public BookImage getBookImage(long id) {
        getBook(id);
        return repository.findBookImage(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El libro " + id + " no tiene una imagen registrada."));
    }
    @Transactional public void deleteBookImage(long id) { requireBookForUpdate(id); repository.deleteBookImage(id); }

    @Transactional
    public BookDto addBook(BookInput input) {
        validateBookInput(input);
        return repository.insertBook(input);
    }

    @Transactional
    public BookDto updateBook(long id, BookInput input) {
        validateBookInput(input); requireBookForUpdate(id); repository.updateBook(id, input); return getBook(id);
    }

    @Transactional
    public CopyDto addCopy(long bookId) {
        requireBookForUpdate(bookId);
        long id = repository.addCopy(bookId);
        return repository.findCopy(id).orElseThrow(() -> notFoundCopy(id));
    }

    public List<CopyDto> listCopies(long bookId) { requireBookForUpdate(bookId); return repository.findCopies(bookId); }
    public CopyDto getCopy(long copyId) { return repository.findCopy(copyId).orElseThrow(() -> notFoundCopy(copyId)); }
    public CopyDto getCopyByTag(String tagPayload) {
        if (blank(tagPayload)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El payload NFC es obligatorio.");
        return repository.findCopyByTag(tagPayload.trim()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró un ejemplar con ese NFC."));
    }

    @Transactional
    public CopyDto bindCopyTag(long copyId, String payload) {
        CopyDto copy = repository.lockCopy(copyId).orElseThrow(() -> notFoundCopy(copyId));
        String expected = "EJEMPLAR:" + copyId;
        if (!expected.equals(payload)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El payload debe ser " + expected + ".");
        try { repository.setCopyTag(copyId, payload); }
        catch (DuplicateKeyException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT, "Esta etiqueta ya está asignada a otro ejemplar.", ex); }
        return getCopy(copyId);
    }

    @Transactional
    public BookDto bindTag(long bookId, String payload) {
        CopyDto legacyCopy = repository.findCopyForBook(bookId).orElseThrow(() -> notFoundBook(bookId));
        if (("LIBRO:" + bookId).equals(payload)) payload = "EJEMPLAR:" + legacyCopy.copyId();
        bindCopyTag(legacyCopy.copyId(), payload);
        return getBook(bookId);
    }

    @Transactional
    public void deleteCopy(long copyId) {
        CopyDto copy = repository.lockCopy(copyId).orElseThrow(() -> notFoundCopy(copyId));
        if (repository.findActiveLoanByCopy(copyId).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede quitar un ejemplar mientras esté prestado.");
        repository.deleteOrRetireCopy(copy.copyId());
    }

    @Transactional
    public void deleteBook(long id) {
        requireBookForUpdate(id);
        if (repository.countActiveLoans(id) > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede quitar un libro mientras tenga ejemplares prestados.");
        repository.deleteBook(id);
    }

    @Transactional
    public LoanDto borrowCopy(long copyId, String borrowerId) {
        if (blank(borrowerId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La matrícula es obligatoria.");
        String borrower = borrowerId.trim();
        repository.findOverdueActiveLoan(borrower, System.currentTimeMillis()).ifPresent(overdue -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tienes un préstamo vencido («" + overdue.bookTitle() + "»). Devuélvelo para poder solicitar otro libro.");
        });
        CopyDto copy = repository.lockCopy(copyId).orElseThrow(() -> notFoundCopy(copyId));
        if (!copy.available()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Este ejemplar ya está prestado.");
        long now = System.currentTimeMillis(), dueAt = now + LOAN_DAYS_MILLIS;
        long loanId = repository.insertLoan(copy, borrower, now, dueAt);
        repository.markCopyBorrowed(copyId, borrower, dueAt);
        return repository.findLoan(loanId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el préstamo."));
    }

    /** Alias temporal para clientes previos: resuelve la primera copia del título. */
    @Transactional public LoanDto borrow(long bookId, String borrowerId) {
        CopyDto copy = repository.findCopyForBookLegacy(bookId).orElseThrow(() -> notFoundBook(bookId));
        return borrowCopy(copy.copyId(), borrowerId);
    }

    @Transactional
    public LoanDto returnCopy(long copyId, String returnedBy, String conditionStatus, String observations) {
        if (blank(returnedBy)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El bibliotecario autenticado es obligatorio.");
        if (blank(conditionStatus)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el estado del ejemplar: GOOD o DAMAGED.");
        String normalizedStatus = conditionStatus.trim().toUpperCase(Locale.ROOT);
        if (!normalizedStatus.equals("GOOD") && !normalizedStatus.equals("DAMAGED")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El estado debe ser GOOD o DAMAGED.");
        String normalizedObservations = blank(observations) ? null : observations.trim();
        if (normalizedStatus.equals("DAMAGED") && normalizedObservations == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Describe el daño observado cuando el estado es DAMAGED.");
        if (normalizedObservations != null && normalizedObservations.length() > 1000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Las observaciones no deben exceder 1000 caracteres.");
        repository.lockCopy(copyId).orElseThrow(() -> notFoundCopy(copyId));
        LoanDto active = repository.findActiveLoanByCopy(copyId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No hay un préstamo activo para este ejemplar."));
        repository.markReturned(active.id(), copyId, System.currentTimeMillis(), returnedBy.trim(), normalizedStatus, normalizedObservations);
        return repository.findLoan(active.id()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el préstamo."));
    }

    /** Compatibilidad interna para consumidores anteriores; nuevas solicitudes HTTP envían conditionStatus. */
    @Transactional public LoanDto returnCopy(long copyId, String returnedBy) { return returnCopy(copyId, returnedBy, "GOOD", null); }

    /** Alias temporal para clientes previos: devuelve el préstamo activo del título. */
    @Transactional public LoanDto returnBook(long bookId, String returnedBy) {
        LoanDto active = repository.findActiveLoan(bookId).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "No hay un préstamo activo para este libro."));
        return returnCopy(active.copyId(), returnedBy);
    }

    public List<LoanDto> listLoans(String borrowerId) { return repository.findLoans(borrowerId); }
    private BookDto requireBookForUpdate(long id) { return repository.lockBook(id).orElseThrow(() -> notFoundBook(id)); }
    private ResponseStatusException notFoundBook(long id) { return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el libro " + id + "."); }
    private ResponseStatusException notFoundCopy(long id) { return new ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el ejemplar " + id + "."); }
    private boolean blank(String value) { return value == null || value.isBlank(); }
    private void validateBookInput(BookInput input) {
        if (input == null || blank(input.title()) || blank(input.author()) || blank(input.category())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Título, autor y categoría son obligatorios.");
    }
    private String normalizeImageContentType(String value) { return value == null ? "" : value.split(";", 2)[0].trim().toLowerCase(Locale.ROOT); }
    private String detectImageContentType(byte[] bytes) {
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47 && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a) return "image/png";
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) return "image/jpeg";
        return "";
    }
    private boolean isDecodableImage(byte[] bytes) { try { return ImageIO.read(new ByteArrayInputStream(bytes)) != null; } catch (IOException | RuntimeException ex) { return false; } }
}
