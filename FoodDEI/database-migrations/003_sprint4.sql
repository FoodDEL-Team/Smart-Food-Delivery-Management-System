BEGIN;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS food_subtotal NUMERIC(10,2);
UPDATE orders SET food_subtotal = total_amount WHERE food_subtotal IS NULL;
ALTER TABLE orders ALTER COLUMN food_subtotal SET NOT NULL;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_fee NUMERIC(10,2) NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS discount_amount NUMERIC(10,2) NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS pricing_strategy VARCHAR(40) NOT NULL DEFAULT 'Normal Pricing';
ALTER TABLE orders ALTER COLUMN delivery_distance DROP NOT NULL;
ALTER TABLE orders ALTER COLUMN delivery_distance DROP DEFAULT;
DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'orders_sprint4_pricing_strategy' AND conrelid='orders'::regclass) THEN
        ALTER TABLE orders ADD CONSTRAINT orders_sprint4_pricing_strategy
            CHECK (pricing_strategy IN ('Normal Pricing', 'Peak-Hour Pricing', 'Express Delivery Pricing', 'Promotional Pricing'));
    END IF;
END $$;
CREATE TABLE IF NOT EXISTS payments (
    payment_id SERIAL PRIMARY KEY,
    order_id INT NOT NULL UNIQUE REFERENCES orders(order_id),
    method VARCHAR(20) NOT NULL CHECK (method = 'Cash'),
    amount NUMERIC(10,2) NOT NULL CHECK (amount > 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('Pending', 'Paid', 'Failed')),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_payments_status ON payments(status);
INSERT INTO payments (order_id, method, amount, status)
SELECT o.order_id, 'Cash', o.total_amount, 'Pending'
FROM orders o
WHERE NOT EXISTS (SELECT 1 FROM payments p WHERE p.order_id = o.order_id);
COMMIT;
