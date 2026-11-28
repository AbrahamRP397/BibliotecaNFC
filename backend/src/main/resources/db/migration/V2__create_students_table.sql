CREATE TABLE students (
    id BIGINT NOT NULL AUTO_INCREMENT,
    matricula VARCHAR(100) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_students_matricula UNIQUE (matricula)
);

CREATE INDEX idx_students_name ON students (full_name);
