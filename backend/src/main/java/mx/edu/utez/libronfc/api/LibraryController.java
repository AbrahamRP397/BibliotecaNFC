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
    public LoginResponse login(@RequestBody LoginRequest request) {
        return store.login(request);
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
    public List<LoanDto> listLoans(@RequestParam(required = false) String borrowerId) {
        return store.listLoans(borrowerId);
    }

    @PostMapping("/loans")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanDto borrow(@RequestBody LoanRequest request) {
        return store.borrow(request.bookId(), request.borrowerId());
    }

    @PostMapping("/loans/return")
    public LoanDto returnBook(@RequestBody ReturnRequest request) {
        return store.returnBook(request);
    }
}
