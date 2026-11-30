package mx.edu.utez.libronfc;

import mx.edu.utez.libronfc.dto.LoanDto;
import mx.edu.utez.libronfc.service.LibraryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class LibraryServiceTest {
    @Autowired private LibraryService store;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void returnsActiveLoanAndAuditsLibrarianWhileKeepingBorrowerIdentity() {
        LoanDto loan = store.borrow(1, "S100");
        assertEquals("S100", loan.borrowerId());
        assertEquals(false, store.getBook(1).available());

        LoanDto returned = store.returnBook(1, "LIBRARIAN-1");
        assertNotNull(returned.returnedAtMillis());
        assertEquals("S100", returned.borrowerId());
        assertEquals("LIBRARIAN-1", returned.returnedBy());
        assertEquals("GOOD", returned.conditionStatus());
        assertEquals(null, returned.observations());
        assertEquals(true, store.getBook(1).available());
    }

    @Test
    void rejectsBorrowingAnUnavailableBook() {
        assertThrows(ResponseStatusException.class, () -> store.borrow(2, "S100"));
    }

    @Test
    void blocksNewLoansAtDueTimeButAllowsLibrarianReturnAndUnlocksAfterReturn() {
        LoanDto overdueLoan = store.borrow(1, "S100");
        jdbc.update("UPDATE loans SET due_at_millis = ? WHERE id = ?", System.currentTimeMillis() - 1L, overdueLoan.id());
        ResponseStatusException blocked = assertThrows(ResponseStatusException.class, () -> store.borrow(3, "S100"));
        assertEquals(409, blocked.getStatusCode().value());
        LoanDto returned = store.returnBook(1, "LIBRARIAN-1");
        assertNotNull(returned.returnedAtMillis());
        assertEquals("LIBRARIAN-1", returned.returnedBy());
        assertEquals(3, store.borrow(3, "S100").bookId());
    }

    @Test
    void filtersLoanHistoryIgnoringBorrowerCase() {
        LoanDto loan = store.borrow(1, "StudentCase");
        assertEquals(1, store.listLoans("studentcase").stream().filter(item -> item.id() == loan.id()).count());
    }

    @Test
    void keepsLoanHistoryAfterDeletingTheReturnedBook() {
        LoanDto loan = store.borrow(3, "S200");
        store.returnBook(3, "LIBRARIAN-1");
        store.deleteBook(3);
        LoanDto historical = store.listLoans("S200").stream().filter(item -> item.id() == loan.id()).findFirst().orElseThrow();
        assertEquals("Introduction to Algorithms", historical.bookTitle());
        assertEquals("LIBRARIAN-1", historical.returnedBy());
    }

    @Test
    void twoCopiesOfOneTitleCanBeBorrowedAndReturnedIndependently() {
        long secondCopyId = store.addCopy(1).copyId();
        long firstCopyId = store.listCopies(1).get(0).copyId();
        LoanDto first = store.borrowCopy(firstCopyId, "S301");
        LoanDto second = store.borrowCopy(secondCopyId, "S302");
        assertEquals(firstCopyId, first.copyId());
        assertEquals(secondCopyId, second.copyId());
        assertEquals(0, store.getBook(1).availableCopies());

        LoanDto returned = store.returnCopy(firstCopyId, "LIBRARIAN-1");
        assertEquals("S301", returned.borrowerId());
        assertEquals(firstCopyId, returned.copyId());
        assertEquals(true, store.getCopy(firstCopyId).available());
        assertEquals(false, store.getCopy(secondCopyId).available());
        assertEquals("S302", store.listLoans("S302").get(0).borrowerId());
    }

    @Test
    void nfcPayloadMustMatchCopyAndRemainUnique() {
        long secondCopyId = store.addCopy(1).copyId();
        store.bindCopyTag(secondCopyId, "EJEMPLAR:" + secondCopyId);
        assertEquals(secondCopyId, store.getCopyByTag("EJEMPLAR:" + secondCopyId).copyId());
        long thirdCopyId = store.addCopy(1).copyId();
        assertThrows(ResponseStatusException.class, () -> store.bindCopyTag(thirdCopyId, "EJEMPLAR:" + secondCopyId));
        assertThrows(ResponseStatusException.class, () -> store.bindCopyTag(thirdCopyId, "INVALIDO"));
    }

    @Test
    void damagedReturnRequiresAndPersistsObservationWithLibrarianAudit() {
        long copyId = store.listCopies(1).get(0).copyId();
        LoanDto active = store.borrowCopy(copyId, "S401");
        assertThrows(ResponseStatusException.class, () -> store.returnCopy(copyId, "LIBRARIAN-1", "DAMAGED", "  "));
        assertThrows(ResponseStatusException.class, () -> store.returnCopy(copyId, "LIBRARIAN-1", "MALTRATADO", "Portada rota"));
        LoanDto returned = store.returnCopy(copyId, "LIBRARIAN-1", " damaged ", "  Portada manchada y esquina doblada  ");
        assertEquals(active.id(), returned.id());
        assertEquals("DAMAGED", returned.conditionStatus());
        assertEquals("Portada manchada y esquina doblada", returned.observations());
        assertEquals("LIBRARIAN-1", returned.returnedBy());
        assertEquals("S401", returned.borrowerId());
    }
}
