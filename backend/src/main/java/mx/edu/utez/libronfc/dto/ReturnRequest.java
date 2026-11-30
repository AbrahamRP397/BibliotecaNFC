package mx.edu.utez.libronfc.dto;

public record ReturnRequest(Long copyId, Long bookId, String conditionStatus, String observations) {
    public ReturnRequest(long bookId) {
        this(null, bookId, null, null);
    }
}
