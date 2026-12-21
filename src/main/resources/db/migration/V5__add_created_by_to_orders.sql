ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS created_by BIGINT REFERENCES users(user_id);

UPDATE orders
SET created_by = customer_id
WHERE created_by IS NULL;
