CREATE TABLE books (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(255) NOT NULL,
    author VARCHAR(255) NOT NULL,
    category VARCHAR(120) NOT NULL,
    tag_payload VARCHAR(255) NULL,
    available BOOLEAN NOT NULL DEFAULT TRUE,
    borrower_id VARCHAR(100) NULL,
    due_at_millis BIGINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_books_tag_payload UNIQUE (tag_payload)
);

CREATE TABLE loans (
    id BIGINT NOT NULL AUTO_INCREMENT,
    book_id BIGINT NOT NULL,
    book_title VARCHAR(255) NOT NULL,
    author VARCHAR(255) NOT NULL,
    borrower_id VARCHAR(100) NOT NULL,
    borrowed_at_millis BIGINT NOT NULL,
    due_at_millis BIGINT NOT NULL,
    returned_at_millis BIGINT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_loans_book_active ON loans (book_id, returned_at_millis);
CREATE INDEX idx_loans_borrower_date ON loans (borrower_id, borrowed_at_millis);

CREATE TABLE app_metadata (
    metadata_key VARCHAR(64) NOT NULL,
    metadata_value VARCHAR(255) NOT NULL,
    PRIMARY KEY (metadata_key)
);
