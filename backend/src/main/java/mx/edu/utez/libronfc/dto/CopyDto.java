package mx.edu.utez.libronfc.dto;

public record CopyDto(
        long copyId,
        long bookId,
        String bookTitle,
        String author,
        String category,
        String tagPayload,
        boolean available,
        String borrowerId,
        Long dueAtMillis,
        boolean retired
) { }
