ALTER TABLE books ADD COLUMN retired BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE book_copies (
    id BIGINT NOT NULL AUTO_INCREMENT,
    book_id BIGINT NOT NULL,
    tag_payload VARCHAR(255) NULL,
    available BOOLEAN NOT NULL DEFAULT TRUE,
    borrower_id VARCHAR(100) NULL,
    due_at_millis BIGINT NULL,
    retired BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    CONSTRAINT fk_book_copies_book FOREIGN KEY (book_id) REFERENCES books (id)
);

CREATE UNIQUE INDEX uq_book_copies_tag_payload ON book_copies (tag_payload);
CREATE INDEX idx_book_copies_book ON book_copies (book_id, retired, available);

-- Una copia por fila histórica; no se fusionan títulos con metadatos iguales.
INSERT INTO book_copies (id, book_id, tag_payload, available, borrower_id, due_at_millis)
SELECT id, id, tag_payload, available, borrower_id, due_at_millis FROM books;

ALTER TABLE loans ADD COLUMN copy_id BIGINT NULL;
UPDATE loans SET copy_id = (
    SELECT MIN(book_copies.id) FROM book_copies WHERE book_copies.book_id = loans.book_id
);
CREATE INDEX idx_loans_copy_active ON loans (copy_id, returned_at_millis);
ALTER TABLE loans ADD CONSTRAINT fk_loans_copy FOREIGN KEY (copy_id) REFERENCES book_copies (id);
