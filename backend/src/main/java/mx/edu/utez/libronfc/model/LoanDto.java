package mx.edu.utez.libronfc.model;

public record LoanDto(
        long id,
        long bookId,
        String bookTitle,
        String author,
        String borrowerId,
        long borrowedAtMillis,
        long dueAtMillis,
        Long returnedAtMillis
) {
    public boolean active() {
        return returnedAtMillis == null;
    }
}
