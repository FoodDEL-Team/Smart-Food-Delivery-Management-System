BEGIN;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS order_type VARCHAR(20) NOT NULL DEFAULT 'Standard';
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'orders_sprint5_order_type' AND conrelid='orders'::regclass) THEN
        ALTER TABLE orders ADD CONSTRAINT orders_sprint5_order_type
            CHECK (order_type IN ('Standard', 'Express', 'Scheduled'));
    END IF;
END $$;
COMMIT;
