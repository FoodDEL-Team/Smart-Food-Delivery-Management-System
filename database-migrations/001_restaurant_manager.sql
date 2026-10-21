-- Run once against an existing database before launching the updated app.
-- The column stays nullable for restaurants created before ownership was tracked.
ALTER TABLE restaurants
    ADD COLUMN IF NOT EXISTS manager_id INT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_restaurants_manager'
    ) THEN
        ALTER TABLE restaurants
            ADD CONSTRAINT fk_restaurants_manager
            FOREIGN KEY (manager_id)
            REFERENCES users (user_id)
            ON DELETE CASCADE;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_restaurants_manager_id
    ON restaurants (manager_id);
