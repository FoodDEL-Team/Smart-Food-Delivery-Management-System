import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** JUnit integration tests using a temporary PostgreSQL schema. */
public class OrderServiceIntegrationTest {
    private static final User CUSTOMER = new User(1, "Customer", "c@test", "Customer");
    private static ConnectionSourceFixture fixture;
    private static OrderService service;

    @Test
    void placeAndCancelOrders() throws Exception {
        fixture = new ConnectionSourceFixture();
        try {
            fixture.setup();
            service = new OrderService(fixture::open);
            reject(() -> service.placeOrder(CUSTOMER, 999, items(1, 2), "Main Street 12", "Hebron"));
            fixture.execute("UPDATE menu_items SET price=99999999.99 WHERE item_id=1");
            reject(() -> place(items(1, 2), "Main Street 12", "Hebron"));
            fixture.execute("UPDATE menu_items SET price=10.10 WHERE item_id=1");
            reject(() -> place(Collections.emptyMap(), "Main Street 12", "Hebron"));
            reject(() -> place(items(1, 0), "Main Street 12", "Hebron"));
            reject(() -> place(items(1, -1), "Main Street 12", "Hebron"));
            reject(() -> place(items(2, 2), "Main Street 12", "Hebron"));
            reject(() -> place(items(3, 2), "Main Street 12", "Hebron"));
            reject(() -> place(items(999, 2), "Main Street 12", "Hebron"));
            reject(() -> place(items(1, 1), "Main Street 12", "Hebron"));
            reject(() -> place(items(1, 2), "Main Street 12", "Bethlehem"));
            for (String address : new String[] { null, "", "   ", "123456", "abc", "Main\nStreet", String.join("", Collections.nCopies(256, "a")) })
                reject(() -> place(items(1, 2), address, "Hebron"));
            reject(() -> place(items(1, 2), "Main Street 12", " "));
            check(scalar("SELECT count(*) FROM orders") == 0, "Rejected requests create no records");
            int id = place(items(1, 2), " Main Street 12 ", " HEBRON ");
            OrderService.OrderSummary order = service.listOrders(CUSTOMER).get(0);
            check(order.id == id && "Pending".equals(order.status), "Order created Pending");
            check(order.total.compareTo(new BigDecimal("20.20")) == 0, "Exact minimum accepted; decimal total correct");
            check("Main Street 12".equals(order.address), "Address trimmed");
            check(scalar("SELECT quantity FROM order_items WHERE order_id=" + id) == 2, "Quantity persisted");
            check(scalar("SELECT count(*) FROM order_status_history WHERE status='Pending'") == 1, "Initial status recorded");
            reject(() -> service.cancelOrder(new User(2, "Other", "other@test", "Customer"), id));
            check(service.listOrders(new User(2, "Other", "other@test", "Customer")).isEmpty(), "Orders are private");
            service.cancelOrder(CUSTOMER, id);
            check("Cancelled".equals(service.listOrders(CUSTOMER).get(0).status), "Pending order cancelled");
            reject(() -> service.cancelOrder(CUSTOMER, id));
            for (String status : new String[] { "Confirmed", "Preparing", "Ready", "Out for Delivery", "Delivered" }) {
                int next = place(items(1, 2), "Main Street 12", "Hebron");
                fixture.execute("UPDATE orders SET status='" + status + "' WHERE order_id=" + next);
                reject(() -> service.cancelOrder(CUSTOMER, next));
            }
            fixture.execute("UPDATE restaurants SET is_open=false WHERE restaurant_id=1");
            reject(() -> place(items(1, 2), "Main Street 12", "Hebron"));
            fixture.execute("UPDATE restaurants SET is_open=true WHERE restaurant_id=1");
            int before = scalar("SELECT count(*) FROM orders");
            fixture.execute("ALTER TABLE order_items ADD CONSTRAINT test_failure CHECK (quantity < 2) NOT VALID");
            assertThrows(SQLException.class, () -> place(items(1, 2), "Main Street 12", "Hebron"));
            check(scalar("SELECT count(*) FROM orders") == before, "Failed detail insert rolls back order");
            fixture.execute("ALTER TABLE order_items DROP CONSTRAINT test_failure");
            int pending = place(items(1, 2), "Main Street 12", "Hebron");
            fixture.execute("ALTER TABLE order_status_history ADD CONSTRAINT test_failure CHECK (status <> 'Cancelled') NOT VALID");
            assertThrows(SQLException.class, () -> service.cancelOrder(CUSTOMER, pending));
            check("Pending".equals(service.listOrders(CUSTOMER).get(0).status), "Failed cancellation history rolls back status");

        } finally { fixture.cleanup(); }
    }
    private static Map<Integer, Integer> items(int id, int count) {
        Map<Integer, Integer> items = new HashMap<Integer, Integer>(); items.put(id, count); return items;
    }
    private static int place(Map<Integer, Integer> items, String address, String zone) throws SQLException {
        return service.placeOrder(CUSTOMER, 1, items, address, zone);
    }
    private interface Operation { void run() throws Exception; }
    private static void reject(Operation operation) throws Exception {
        assertThrows(IllegalArgumentException.class, operation::run);
    }
    private static void check(boolean result, String message) {
        assertTrue(result, message);
    }
    private static int scalar(String sql) throws SQLException {
        try (Connection c = fixture.open(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            r.next(); return r.getInt(1);
        }
    }
    private static class ConnectionSourceFixture {
        private final String schema = "sprint2_test_" + UUID.randomUUID().toString().replace("-", "");
        private boolean created;
        Connection open() throws SQLException {
            Connection c = DBConnection.connect();
            try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + schema); }
            catch (SQLException ex) { c.close(); throw ex; }
            return c;
        }
        void execute(String sql) throws SQLException {
            try (Connection c = open(); Statement s = c.createStatement()) { s.execute(sql); }
        }
        void setup() throws Exception {
            try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
                s.execute("CREATE SCHEMA " + schema); created = true;
            }
            execute("CREATE TABLE users (user_id INT PRIMARY KEY)");
            execute("INSERT INTO users VALUES (1), (2)");
            execute("CREATE TABLE restaurants (restaurant_id INT PRIMARY KEY, manager_id INT REFERENCES users(user_id), name TEXT, is_open BOOLEAN, delivery_zone TEXT, minimum_order NUMERIC(10,2))");
            execute("INSERT INTO restaurants (restaurant_id, name, is_open, delivery_zone, minimum_order) VALUES (1, 'Test', true, 'Hebron', 20.20), (2, 'Other', true, 'Hebron', 0)");
            execute("CREATE TABLE menu_items (item_id INT PRIMARY KEY, restaurant_id INT REFERENCES restaurants, price NUMERIC(10,2), is_available BOOLEAN)");
            execute("INSERT INTO menu_items VALUES (1, 1, 10.10, true), (2, 1, 20, false), (3, 2, 20, true)");
            execute("CREATE TABLE drivers (driver_id INT PRIMARY KEY, user_id INT REFERENCES users(user_id))");
            execute("CREATE TABLE orders (order_id SERIAL PRIMARY KEY, user_id INT REFERENCES users, restaurant_id INT REFERENCES restaurants, "
                    + "driver_id INT REFERENCES drivers(driver_id), order_type VARCHAR(20) NOT NULL DEFAULT 'Standard', status TEXT NOT NULL DEFAULT 'Pending', "
                    + "delivery_address VARCHAR(255), scheduled_for TIMESTAMP, delivery_distance NUMERIC(8,2), "
                    + "delivery_fee NUMERIC(10,2) NOT NULL DEFAULT 0, food_subtotal NUMERIC(10,2) NOT NULL, "
                    + "pricing_strategy VARCHAR(40) NOT NULL DEFAULT 'Normal Pricing', discount_amount NUMERIC(10,2) NOT NULL DEFAULT 0, "
                    + "total_amount NUMERIC(10,2), created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            execute("CREATE TABLE order_items (order_item_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, item_id INT REFERENCES menu_items, quantity INT CHECK (quantity>0), price_at_order NUMERIC(10,2))");
            execute("CREATE TABLE order_status_history (history_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, status TEXT)");
            execute("CREATE TABLE payments (payment_id SERIAL PRIMARY KEY, order_id INT UNIQUE REFERENCES orders, method VARCHAR(20) NOT NULL DEFAULT 'Cash', amount NUMERIC(10,2) NOT NULL, status VARCHAR(20) NOT NULL DEFAULT 'Pending', paid_at TIMESTAMP)");
            execute("CREATE TABLE notifications (notification_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, recipient_user_id INT REFERENCES users(user_id), recipient_role VARCHAR(20), message VARCHAR(500), created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, status VARCHAR(20) DEFAULT 'Pending')");
        }
        void cleanup() throws SQLException {
            if (created) try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
                s.execute("DROP SCHEMA " + schema + " CASCADE");
            }
        }
    }
}
