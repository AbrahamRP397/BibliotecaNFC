package mx.edu.utez.libronfc.dto;

public record BookDto(
        long id,
        String title,
        String author,
        String category,
        String tagPayload,
        boolean available,
        String borrowerId,
        Long dueAtMillis,
        int totalCopies,
        int availableCopies
) { }
