ALTER TABLE loans ADD COLUMN condition_status VARCHAR(16) NULL;
ALTER TABLE loans ADD COLUMN observations VARCHAR(1000) NULL;
ALTER TABLE loans ADD CONSTRAINT chk_loans_condition_status CHECK (condition_status IS NULL OR condition_status IN ('GOOD', 'DAMAGED'));
