package mx.edu.utez.libronfc.api;

import mx.edu.utez.libronfc.model.BookDto;
import mx.edu.utez.libronfc.model.BookInput;
import mx.edu.utez.libronfc.model.CatalogBookDto;
import mx.edu.utez.libronfc.model.LoanDto;
import mx.edu.utez.libronfc.model.LoanRequest;
import mx.edu.utez.libronfc.model.LoginRequest;
import mx.edu.utez.libronfc.model.LoginResponse;
import mx.edu.utez.libronfc.model.ReturnRequest;
import mx.edu.utez.libronfc.model.TagInput;
import mx.edu.utez.libronfc.service.LibraryStore;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LibraryController {
    private final LibraryStore store;
    private final JdbcTemplate jdbc;

    public LibraryController(LibraryStore store, JdbcTemplate jdbc) {
        this.store = store;
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        jdbc.queryForObject("SELECT 1", Integer.class);
        return Map.of("status", "ok", "storage", "jdbc");
    }

    @PostMapping("/auth/login")
    public LoginResponse login(@RequestBody LoginRequest request, Authentication authentication) {
        return store.login(request, authentication.getName(), role(authentication));
    }

    @GetMapping("/books")
    public List<CatalogBookDto> listBooks() {
        return store.listBooks().stream().map(CatalogBookDto::from).toList();
    }

    @GetMapping("/books/{id}")
    public CatalogBookDto getBook(@PathVariable long id) {
        return CatalogBookDto.from(store.getBook(id));
    }

    @PostMapping("/books")
    @ResponseStatus(HttpStatus.CREATED)
    public BookDto addBook(@RequestBody BookInput input) {
        return store.addBook(input);
    }

    @PutMapping("/books/{id}/tag")
    public BookDto bindTag(@PathVariable long id, @RequestBody TagInput input) {
        return store.bindTag(id, input == null ? null : input.tagPayload());
    }

    @DeleteMapping("/books/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBook(@PathVariable long id) {
        store.deleteBook(id);
    }

    @GetMapping("/loans")
    public List<LoanDto> listLoans(@RequestParam(required = false) String borrowerId, Authentication authentication) {
        if (isAdmin(authentication)) return store.listLoans(borrowerId);
        if (borrowerId != null && !borrowerId.isBlank()
                && !borrowerId.equalsIgnoreCase(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo puedes consultar tus propios préstamos.");
        }
        return store.listLoans(authentication.getName());
    }

    @PostMapping("/loans")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanDto borrow(@RequestBody LoanRequest request, Authentication authentication) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El libro es obligatorio.");
        String borrowerId;
        if (isAdmin(authentication)) {
            borrowerId = request.borrowerId();
        } else {
            if (request.borrowerId() != null && !request.borrowerId().isBlank()
                    && !request.borrowerId().equalsIgnoreCase(authentication.getName())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes registrar préstamos para otra matrícula.");
            }
            borrowerId = authentication.getName();
        }
        return store.borrow(request.bookId(), borrowerId);
    }

    @PostMapping("/loans/return")
    public LoanDto returnBook(@RequestBody ReturnRequest request, Authentication authentication) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El libro es obligatorio.");
        return store.returnBook(request.bookId(), authentication.getName(), isAdmin(authentication));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    private String role(Authentication authentication) {
        return isAdmin(authentication) ? "ADMIN" : "STUDENT";
    }
}
