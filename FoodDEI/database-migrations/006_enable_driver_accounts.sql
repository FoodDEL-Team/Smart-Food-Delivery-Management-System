-- Allow the Driver role exposed by the sign-up interface.
BEGIN;

ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users
    ADD CONSTRAINT users_role_check
    CHECK (role IN ('Customer', 'Driver', 'Manager'));

COMMIT;
