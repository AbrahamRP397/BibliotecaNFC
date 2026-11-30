package mx.edu.utez.libronfc.dto;

public record LoanRequest(Long copyId, String borrowerId, Long bookId) {
    public LoanRequest(long bookId, String borrowerId) {
        this(null, borrowerId, bookId);
    }
}
