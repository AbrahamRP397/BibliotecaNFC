package mx.edu.utez.libronfc;

import mx.edu.utez.libronfc.model.LoanDto;
import mx.edu.utez.libronfc.model.ReturnRequest;
import mx.edu.utez.libronfc.service.LibraryStore;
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
class LibraryStoreTest {
    @Autowired
    private LibraryStore store;

    @Test
    void allowsBorrowAndReturnForTheSameStudent() {
        LoanDto loan = store.borrow(1, "S100");

        assertEquals("S100", loan.borrowerId());
        assertEquals(false, store.getBook(1).available());

        LoanDto returned = store.returnBook(new ReturnRequest(1, "S100", "STUDENT"));
        assertNotNull(returned.returnedAtMillis());
        assertEquals(true, store.getBook(1).available());
    }

    @Test
    void rejectsBorrowingAnUnavailableBook() {
        assertThrows(ResponseStatusException.class, () -> store.borrow(2, "S100"));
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
        store.returnBook(new ReturnRequest(3, "S200", "STUDENT"));
        store.deleteBook(3);

        LoanDto historical = store.listLoans("S200").stream()
                .filter(item -> item.id() == loan.id()).findFirst().orElseThrow();
        assertEquals("Introduction to Algorithms", historical.bookTitle());
    }
}
