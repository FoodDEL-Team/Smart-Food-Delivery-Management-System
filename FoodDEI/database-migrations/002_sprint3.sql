
BEGIN;
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS distance_to_restaurant NUMERIC(8,2);
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS average_speed NUMERIC(8,2);
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS location_restaurant_id INT REFERENCES restaurants(restaurant_id);
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='driver_distance_positive' AND conrelid='drivers'::regclass) THEN
        ALTER TABLE drivers ADD CONSTRAINT driver_distance_positive CHECK (distance_to_restaurant >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='driver_speed_positive' AND conrelid='drivers'::regclass) THEN
        ALTER TABLE drivers ADD CONSTRAINT driver_speed_positive CHECK (average_speed > 0);
    END IF;
END $$;
COMMIT;
