package mx.edu.utez.libronfc.controller;

import mx.edu.utez.libronfc.dto.BookDto;
import mx.edu.utez.libronfc.dto.BookImage;
import mx.edu.utez.libronfc.dto.BookInput;
import mx.edu.utez.libronfc.dto.CatalogBookDto;
import mx.edu.utez.libronfc.dto.CopyDto;
import mx.edu.utez.libronfc.dto.LoanDto;
import mx.edu.utez.libronfc.dto.LoginRequest;
import mx.edu.utez.libronfc.dto.LoginResponse;
import mx.edu.utez.libronfc.dto.ReturnRequest;
import mx.edu.utez.libronfc.dto.TagInput;
import mx.edu.utez.libronfc.service.LibraryService;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LibraryController {
    private final LibraryService store;
    private final JdbcTemplate jdbc;

    public LibraryController(LibraryService store, JdbcTemplate jdbc) { this.store = store; this.jdbc = jdbc; }

    @GetMapping("/health") public Map<String, String> health() { jdbc.queryForObject("SELECT 1", Integer.class); return Map.of("status", "ok", "storage", "jdbc"); }

    @PostMapping("/auth/login")
    public LoginResponse login(@RequestBody Map<String, Object> body, Authentication authentication) {
        if (body != null && body.containsKey("role")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El rol se infiere de las credenciales y no se envía en el inicio de sesión.");
        String identifier = body != null && body.get("identifier") != null ? body.get("identifier").toString() : null;
        return store.login(new LoginRequest(identifier), authentication.getName(), role(authentication));
    }

    @GetMapping("/books") public List<CatalogBookDto> listBooks() { return store.listBooks().stream().map(CatalogBookDto::from).toList(); }
    @GetMapping("/books/{id}") public CatalogBookDto getBook(@PathVariable long id) { return CatalogBookDto.from(store.getBook(id)); }

    @PutMapping(value = "/books/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public BookDto uploadBookImage(@PathVariable long id, @RequestPart("file") MultipartFile file) { return store.saveBookImage(id, file); }
    @GetMapping("/books/{id}/image")
    public ResponseEntity<byte[]> getBookImage(@PathVariable long id) { BookImage image = store.getBookImage(id); return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType())).body(image.data()); }
    @DeleteMapping("/books/{id}/image") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteBookImage(@PathVariable long id) { store.deleteBookImage(id); }

    @PostMapping("/books") @ResponseStatus(HttpStatus.CREATED) public BookDto addBook(@RequestBody BookInput input) { return store.addBook(input); }
    @PutMapping("/books/{id}") public BookDto updateBook(@PathVariable long id, @RequestBody BookInput input) { return store.updateBook(id, input); }
    @PutMapping("/books/{id}/tag") public BookDto bindLegacyTag(@PathVariable long id, @RequestBody TagInput input) { return store.bindTag(id, input == null ? null : input.tagPayload()); }
    @DeleteMapping("/books/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteBook(@PathVariable long id) { store.deleteBook(id); }

    @PostMapping("/books/{bookId}/copies") @ResponseStatus(HttpStatus.CREATED)
    public CopyDto addCopy(@PathVariable long bookId) { return store.addCopy(bookId); }
    @GetMapping("/books/{bookId}/copies") public List<CopyDto> listCopies(@PathVariable long bookId) { return store.listCopies(bookId); }
    @GetMapping("/copies/{copyId}") public CopyDto getCopy(@PathVariable long copyId, Authentication authentication) { return visibleCopy(store.getCopy(copyId), authentication); }
    @GetMapping("/copies/by-tag") public CopyDto getCopyByTag(@RequestParam String tagPayload, Authentication authentication) { return visibleCopy(store.getCopyByTag(tagPayload), authentication); }
    @PutMapping("/copies/{copyId}/tag") public CopyDto bindCopyTag(@PathVariable long copyId, @RequestBody TagInput input) { return store.bindCopyTag(copyId, input == null ? null : input.tagPayload()); }
    @DeleteMapping("/copies/{copyId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void deleteCopy(@PathVariable long copyId) { store.deleteCopy(copyId); }

    @GetMapping("/loans")
    public List<LoanDto> listLoans(@RequestParam(required = false) String borrowerId, Authentication authentication) {
        if (isAdmin(authentication) || hasRole(authentication, "LIBRARIAN")) return store.listLoans(borrowerId);
        if (borrowerId != null && !borrowerId.isBlank() && !borrowerId.equalsIgnoreCase(authentication.getName())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes consultar tus propios préstamos.");
        return store.listLoans(authentication.getName());
    }

    @PostMapping("/loans") @ResponseStatus(HttpStatus.CREATED)
    public LoanDto borrow(@RequestBody Map<String, Object> body, Authentication authentication) {
        if (body == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El ejemplar es obligatorio.");
        Object requestedBorrower = body.get("borrowerId");
        if (requestedBorrower != null && !requestedBorrower.toString().isBlank() && !requestedBorrower.toString().equalsIgnoreCase(authentication.getName())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes solicitar libros para tu cuenta.");
        if (body.get("copyId") instanceof Number copyId) return store.borrowCopy(copyId.longValue(), authentication.getName());
        if (body.get("bookId") instanceof Number bookId) return store.borrow(bookId.longValue(), authentication.getName());
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El identificador copyId es obligatorio.");
    }

    @PostMapping("/loans/return")
    public LoanDto returnBook(@RequestBody ReturnRequest body, Authentication authentication) {
        if (body == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El ejemplar es obligatorio.");
        if (body.copyId() != null) return store.returnCopy(body.copyId(), authentication.getName(), body.conditionStatus(), body.observations());
        if (body.bookId() != null) return store.returnBook(body.bookId(), authentication.getName());
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El identificador copyId es obligatorio.");
    }

    private CopyDto visibleCopy(CopyDto copy, Authentication authentication) {
        if (isAdmin(authentication) || hasRole(authentication, "LIBRARIAN")) return copy;
        return new CopyDto(copy.copyId(), copy.bookId(), copy.bookTitle(), copy.author(), copy.category(),
                copy.tagPayload(), copy.available(), null, null, copy.retired());
    }
    private boolean isAdmin(Authentication authentication) { return hasRole(authentication, "ADMIN"); }
    private boolean hasRole(Authentication authentication, String role) { return authentication.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role)); }
    private String role(Authentication authentication) { if (hasRole(authentication, "ADMIN")) return "ADMIN"; if (hasRole(authentication, "LIBRARIAN")) return "LIBRARIAN"; return "STUDENT"; }
}
