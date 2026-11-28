ALTER TABLE books
    ADD COLUMN image_data ${book_image_blob_type} NULL;

ALTER TABLE books
    ADD COLUMN image_content_type VARCHAR(32) NULL;
