CREATE TABLE staff_accounts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(100) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(16) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at_millis BIGINT NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uq_staff_accounts_username UNIQUE (username),
    CONSTRAINT chk_staff_accounts_role CHECK (role IN ('ADMIN', 'LIBRARIAN'))
);
CREATE INDEX idx_staff_accounts_role_active ON staff_accounts (role, active);
