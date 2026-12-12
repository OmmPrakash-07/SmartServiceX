ALTER TABLE users ADD COLUMN IF NOT EXISTS employee_id INTEGER;
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_employee_id
    ON users(employee_id) WHERE employee_id IS NOT NULL;
