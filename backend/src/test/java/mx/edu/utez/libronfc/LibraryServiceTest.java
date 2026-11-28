package mx.edu.utez.libronfc;

import mx.edu.utez.libronfc.dto.LoanDto;
import org.springframework.beans.factory.annotation.Autowired;
import mx.edu.utez.libronfc.service.LibraryService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class LibraryServiceTest {
    @Autowired
    private LibraryService store;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void allowsBorrowAndReturnForTheSameStudent() {
        LoanDto loan = store.borrow(1, "S100");

        assertEquals("S100", loan.borrowerId());
        assertEquals(false, store.getBook(1).available());

        LoanDto returned = store.returnBook(1, "S100");
        assertNotNull(returned.returnedAtMillis());
        assertEquals(true, store.getBook(1).available());
    }

    @Test
    void rejectsBorrowingAnUnavailableBook() {
        assertThrows(ResponseStatusException.class, () -> store.borrow(2, "S100"));
    }

    @Test
    void blocksNewLoansAtDueTimeButAllowsReturnAndUnlocksAfterReturn() {
        LoanDto overdueLoan = store.borrow(1, "S100");
        jdbc.update("UPDATE loans SET due_at_millis = ? WHERE id = ?",
                System.currentTimeMillis() - 1L, overdueLoan.id());

        ResponseStatusException blocked = assertThrows(ResponseStatusException.class,
                () -> store.borrow(3, "S100"));
        assertEquals(409, blocked.getStatusCode().value());

        LoanDto returned = store.returnBook(1, "S100");
        assertNotNull(returned.returnedAtMillis());
        assertEquals(3, store.borrow(3, "S100").bookId());
    }

    @Test
    void filtersLoanHistoryIgnoringBorrowerCase() {
        LoanDto loan = store.borrow(1, "StudentCase");

        assertEquals(1, store.listLoans("studentcase").stream()
                .filter(item -> item.id() == loan.id()).count());
    }

    @Test
    void keepsLoanHistoryAfterDeletingTheReturnedBook() {
        LoanDto loan = store.borrow(3, "S200");
        store.returnBook(3, "S200");
        store.deleteBook(3);

        LoanDto historical = store.listLoans("S200").stream()
                .filter(item -> item.id() == loan.id()).findFirst().orElseThrow();
        assertEquals("Introduction to Algorithms", historical.bookTitle());
    }
}
