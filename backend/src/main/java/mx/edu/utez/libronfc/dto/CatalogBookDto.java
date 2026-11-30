package mx.edu.utez.libronfc.dto;

public record CatalogBookDto(
        long id,
        String title,
        String author,
        String category,
        String tagPayload,
        boolean available,
        int totalCopies,
        int availableCopies
) {
    public static CatalogBookDto from(BookDto book) {
        return new CatalogBookDto(book.id(), book.title(), book.author(), book.category(), null,
                book.availableCopies() > 0, book.totalCopies(), book.availableCopies());
    }
}
