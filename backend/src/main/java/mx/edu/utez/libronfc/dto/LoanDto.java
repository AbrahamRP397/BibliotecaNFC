package mx.edu.utez.libronfc.dto;

public record LoanDto(
        long id,
        long copyId,
        long bookId,
        String bookTitle,
        String author,
        String borrowerId,
        long borrowedAtMillis,
        long dueAtMillis,
        Long returnedAtMillis,
        String returnedBy,
        String conditionStatus,
        String observations
) {
    public boolean active() {
        return returnedAtMillis == null;
    }
}
