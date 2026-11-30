BEGIN;

CREATE TABLE users (
    user_id SERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(20) NOT NULL,
    CHECK (role IN ('Customer', 'Driver', 'Manager'))
);

CREATE TABLE restaurants (
    restaurant_id SERIAL PRIMARY KEY,
    manager_id INT NOT NULL,
    name VARCHAR(150) NOT NULL,
    address VARCHAR(255) NOT NULL,
    is_open BOOLEAN NOT NULL DEFAULT TRUE,
    minimum_order DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    delivery_zone VARCHAR(150) NOT NULL,
    CONSTRAINT fk_restaurants_manager
        FOREIGN KEY (manager_id)
        REFERENCES users (user_id)
        ON DELETE CASCADE,
    CHECK (minimum_order >= 0)
);

CREATE INDEX idx_restaurants_manager_id ON restaurants (manager_id);

CREATE TABLE menu_items (
    item_id SERIAL PRIMARY KEY,
    restaurant_id INT NOT NULL,
    name VARCHAR(150) NOT NULL,
    price DECIMAL(10, 2) NOT NULL,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT fk_menu_items_restaurant
        FOREIGN KEY (restaurant_id)
        REFERENCES restaurants (restaurant_id),

    CHECK (price >= 0)
);

CREATE TABLE drivers (
    driver_id SERIAL PRIMARY KEY,
    user_id INT UNIQUE REFERENCES users (user_id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    driver_type VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'Available',
    distance_to_restaurant DECIMAL(8, 2),
    average_speed DECIMAL(8, 2),
    max_distance DECIMAL(8, 2),
    location_restaurant_id INT REFERENCES restaurants (restaurant_id) ON DELETE SET NULL,

    CHECK (driver_type IN ('Bicycle', 'Motorcycle', 'Car', 'ElectricVehicle')),
    CHECK (status IN ('Available', 'Busy', 'Unavailable')),
    CHECK (distance_to_restaurant IS NULL OR distance_to_restaurant >= 0),
    CHECK (average_speed IS NULL OR average_speed > 0),
    CHECK (max_distance IS NULL OR max_distance >= 0)
);

CREATE INDEX idx_drivers_location_restaurant ON drivers (location_restaurant_id);

CREATE TABLE orders (
    order_id SERIAL PRIMARY KEY,
    user_id INT NOT NULL,
    restaurant_id INT NOT NULL,
    driver_id INT NULL,
    order_type VARCHAR(20) NOT NULL DEFAULT 'Standard',
    status VARCHAR(30) NOT NULL DEFAULT 'Pending',
    delivery_address VARCHAR(255) NOT NULL,
    scheduled_for TIMESTAMP NULL,
    delivery_distance DECIMAL(8, 2),
    delivery_fee DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    food_subtotal DECIMAL(10, 2) NOT NULL,
    pricing_strategy VARCHAR(40) NOT NULL DEFAULT 'Normal Pricing',
    discount_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(10, 2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_orders_user
        FOREIGN KEY (user_id)
        REFERENCES users (user_id),

    CONSTRAINT fk_orders_restaurant
        FOREIGN KEY (restaurant_id)
        REFERENCES restaurants (restaurant_id),

    CONSTRAINT fk_orders_driver
        FOREIGN KEY (driver_id)
        REFERENCES drivers (driver_id),

    CHECK (order_type IN ('Standard', 'Express', 'Scheduled')),
    CHECK (status IN (
        'Pending', 'Confirmed', 'Preparing', 'Ready',
        'Out for Delivery', 'Delivered', 'Cancelled'
    )),
    CHECK (delivery_distance >= 0),
    CHECK (delivery_fee >= 0),
    CHECK (food_subtotal >= 0),
    CHECK (pricing_strategy IN ('Normal Pricing', 'Peak-Hour Pricing', 'Express Delivery Pricing', 'Promotional Pricing')),
    CHECK (discount_amount >= 0),
    CHECK (total_amount >= 0)
);

CREATE TABLE order_items (
    order_item_id SERIAL PRIMARY KEY,
    order_id INT NOT NULL,
    item_id INT NOT NULL,
    quantity INT NOT NULL,
    price_at_order DECIMAL(10, 2) NOT NULL,

    CONSTRAINT fk_order_items_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id)
        ON DELETE CASCADE,

    CONSTRAINT fk_order_items_menu_item
        FOREIGN KEY (item_id)
        REFERENCES menu_items (item_id),

    CHECK (quantity > 0),
    CHECK (price_at_order >= 0)
);

CREATE TABLE payments (
    payment_id SERIAL PRIMARY KEY,
    order_id INT NOT NULL UNIQUE,
    method VARCHAR(20) NOT NULL DEFAULT 'Cash',
    amount DECIMAL(10, 2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'Pending',
    paid_at TIMESTAMP NULL,

    CONSTRAINT fk_payments_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id),

    CHECK (method = 'Cash'),
    CHECK (status IN ('Pending', 'Paid', 'Failed', 'Refunded')),
    CHECK (amount >= 0)
);

CREATE TABLE order_status_history (
    history_id SERIAL PRIMARY KEY,
    order_id INT NOT NULL,
    status VARCHAR(30) NOT NULL,
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_status_history_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id)
        ON DELETE CASCADE
);

CREATE TABLE notifications (
    notification_id SERIAL PRIMARY KEY,
    order_id INT NOT NULL,
    recipient_user_id INT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    recipient_role VARCHAR(20) NOT NULL,
    message VARCHAR(500) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'Pending',

    CONSTRAINT fk_notifications_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id)
        ON DELETE CASCADE,

    CHECK (status IN ('Pending', 'Sent', 'Failed')),
    CHECK (recipient_role IN ('Customer', 'Restaurant', 'Driver'))
);

CREATE INDEX idx_notifications_order_id ON notifications (order_id);
CREATE INDEX idx_notifications_recipient_user_id ON notifications (recipient_user_id);

COMMIT;
