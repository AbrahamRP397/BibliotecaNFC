package mx.edu.utez.libronfc.model;

public record CatalogBookDto(
        long id,
        String title,
        String author,
        String category,
        String tagPayload,
        boolean available
) {
    public static CatalogBookDto from(BookDto book) {
        return new CatalogBookDto(book.id(), book.title(), book.author(), book.category(), book.tagPayload(), book.available());
    }
}
