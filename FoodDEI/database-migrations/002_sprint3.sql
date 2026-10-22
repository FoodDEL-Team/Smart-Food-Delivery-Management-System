-- Distances and speeds are entered manually for this student project.
BEGIN;
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS distance_to_restaurant NUMERIC(8,2);
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS average_speed NUMERIC(8,2);
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS location_restaurant_id INT REFERENCES restaurants(restaurant_id);
ALTER TABLE drivers ADD CONSTRAINT driver_distance_positive CHECK (distance_to_restaurant >= 0);
ALTER TABLE drivers ADD CONSTRAINT driver_speed_positive CHECK (average_speed > 0);
COMMIT;
