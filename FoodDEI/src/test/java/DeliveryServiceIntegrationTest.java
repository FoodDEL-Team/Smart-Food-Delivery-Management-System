import java.sql.*;
import java.util.*;

public class DeliveryServiceIntegrationTest {
    private static final String SCHEMA = "sprint3_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final User MANAGER = new User(1, "Manager", "manager@test", "Manager");
    private static int checks;

    // No email or SMS is sent during tests.
    private static class MockNotificationService implements NotificationService {
        final List<String> messages = new ArrayList<String>();
        public void send(Connection c, int orderId, String message) { messages.add(message); }
    }

    public static void main(String[] args) throws Exception {
        check(DriverType.named("Bicycle").canDeliver(new java.math.BigDecimal("10.00"), 5, null,
                new java.math.BigDecimal("1.00")), "Bicycles accept orders within their distance and load limits");
        check(!DriverType.named("Bicycle").canDeliver(new java.math.BigDecimal("10.01"), 1, null,
                new java.math.BigDecimal("1.00")), "Bicycles reject deliveries beyond their distance limit");
        check(DriverType.named("Motorcycle").canDeliver(new java.math.BigDecimal("30.00"), 15, null,
                new java.math.BigDecimal("1.00")), "Motorcycles accept medium-distance deliveries");
        check(!DriverType.named("Motorcycle").canDeliver(new java.math.BigDecimal("30.01"), 1, null,
                new java.math.BigDecimal("1.00")), "Motorcycles reject deliveries beyond their distance limit");
        check(DriverType.named("Car").canDeliver(new java.math.BigDecimal("40.00"), 20, null,
                new java.math.BigDecimal("1.00")), "Cars can handle larger item loads");
        check(!DriverType.named("Motorcycle").canDeliver(new java.math.BigDecimal("5.00"), 20, null,
                new java.math.BigDecimal("1.00")), "Motorcycles reject loads above their capacity");
        check(DriverType.named("ElectricVehicle").canDeliver(new java.math.BigDecimal("6.00"), 10,
                new java.math.BigDecimal("10.00"), new java.math.BigDecimal("4.00")),
                "Electric vehicles accept routes within the available range");
        check(!DriverType.named("ElectricVehicle").canDeliver(new java.math.BigDecimal("6.01"), 1,
                new java.math.BigDecimal("10.00"), new java.math.BigDecimal("4.00")),
                "Electric vehicles reject routes beyond the available range");
        check(!DriverType.named("ElectricVehicle").canDeliver(new java.math.BigDecimal("5.00"), 1, null,
                new java.math.BigDecimal("1.00")), "Electric vehicles require a configured available range");
        boolean created = false;
        try {
            try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
                s.execute("CREATE SCHEMA " + SCHEMA); created = true;
            }
            setup();
            MockNotificationService mock = new MockNotificationService();
            DeliveryService service = new DeliveryService(DeliveryServiceIntegrationTest::open, mock);
            reject(() -> service.assignDriver(null, 1, "Nearest Driver"));
            reject(() -> service.assignDriver(new User(2, "Customer", "c@test", "Customer"), 1, "Nearest Driver"));
            reject(() -> service.assignDriver(new User(3, "Other", "m@test", "Manager"), 1, "Nearest Driver"));
            reject(() -> service.assignDriver(MANAGER, 1, "Unknown"));
            check(service.assignDriver(MANAGER, 1, "Nearest Driver") == 1, "Nearest available driver selected");
            check(scalar("SELECT driver_id FROM orders WHERE order_id=1") == 1, "Driver saved on order");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Busy'") == 1, "Driver becomes Busy");
            check(mock.messages.size() == 1 && mock.messages.get(0).contains("assigned"), "Assignment notification generated");
            reject(() -> service.assignDriver(MANAGER, 1, "Nearest Driver"));
            check(service.assignDriver(MANAGER, 2, "Fastest Driver") == 2, "Fastest estimated trip selected");
            reject(() -> service.assignDriver(MANAGER, 3, "Nearest Driver"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=3 AND driver_id IS NULL") == 1, "No available driver leaves order unchanged");
            reject(() -> service.changeStatus(MANAGER, 1, "Delivered"));
            service.changeStatus(MANAGER, 1, "Preparing");
            service.changeStatus(MANAGER, 1, "Ready");
            service.changeStatus(MANAGER, 1, "Out for Delivery");
            service.changeStatus(MANAGER, 1, "Delivered");
            check(mock.messages.get(mock.messages.size()-2).contains("Out for Delivery"), "Out for delivery notification generated");
            check(mock.messages.get(mock.messages.size()-1).contains("Delivered"), "Delivered notification generated");
            check(scalar("SELECT count(*) FROM order_status_history WHERE order_id=1") == 4, "Status history saved");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Available'") == 1, "Delivered driver is available again");
            reject(() -> service.changeStatus(MANAGER, 1, "Delivered"));
            reject(() -> service.assignDriver(MANAGER, 1, "Nearest Driver"));
            reject(() -> service.changeStatus(MANAGER, 4, "Out for Delivery"));
            reject(() -> service.assignDriver(MANAGER, 5, "Nearest Driver"));
            service.changeStatus(MANAGER, 5, "Confirmed");
            check(mock.messages.get(mock.messages.size()-1).contains("Confirmed"), "Other status changes notify too");

            execute("UPDATE drivers SET status='Available' WHERE driver_id IN (1,2)");
            check(service.assignDriver(MANAGER, 3, "Fastest Driver") == 2, "Faster driver wins despite being farther away");
            execute("UPDATE drivers SET status='Unavailable'");
            execute("UPDATE drivers SET status='Available', average_speed=NULL WHERE driver_id=1");
            reject(() -> service.assignDriver(MANAGER, 4, "Fastest Driver"));

            execute("UPDATE drivers SET average_speed=10 WHERE driver_id=1");
            DeliveryService stored = new DeliveryService(DeliveryServiceIntegrationTest::open, new DatabaseNotificationService());
            stored.assignDriver(MANAGER, 4, "Nearest Driver");
            stored.changeStatus(MANAGER, 4, "Out for Delivery");
            stored.changeStatus(MANAGER, 4, "Delivered");
            check(scalar("SELECT count(*) FROM notifications WHERE order_id=4") == 3, "Delivery notifications persisted");

            NotificationService failing = (c, id, message) -> { throw new SQLException("Test notification failure"); };
            DeliveryService broken = new DeliveryService(DeliveryServiceIntegrationTest::open, failing);
            expectSqlFailure(() -> broken.assignDriver(MANAGER, 5, "Nearest Driver"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=5 AND driver_id IS NULL") == 1, "Failed notification rolls back assignment");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Available'") == 1, "Failed assignment rolls back driver status");
            expectSqlFailure(() -> broken.changeStatus(MANAGER, 5, "Preparing"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=5 AND status='Confirmed'") == 1, "Failed notification rolls back order status");
            check(scalar("SELECT count(*) FROM order_status_history WHERE order_id=5") == 1, "Failed notification rolls back history");
            System.out.println("PASS: " + checks + " Sprint 3 integration checks");
        } finally {
            if (created) try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
                s.execute("DROP SCHEMA " + SCHEMA + " CASCADE");
            }
        }
    }

    private static Connection open() throws SQLException {
        Connection c = DBConnection.connect();
        try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + SCHEMA); }
        catch (SQLException ex) { c.close(); throw ex; }
        return c;
    }
    private static void execute(String sql) throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement()) { s.execute(sql); }
    }
    private static int scalar(String sql) throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            r.next(); return r.getInt(1);
        }
    }
    private interface Operation { void run() throws Exception; }
    private static void reject(Operation operation) throws Exception {
        try { operation.run(); throw new AssertionError("Invalid operation accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static void expectSqlFailure(Operation operation) throws Exception {
        try { operation.run(); throw new AssertionError("Expected database failure"); }
        catch (SQLException expected) { checks++; }
    }
    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks++;
    }
    private static void setup() throws SQLException {
        execute("CREATE TABLE users (user_id INT PRIMARY KEY)");
        execute("INSERT INTO users VALUES (1),(2),(3)");
        execute("CREATE TABLE restaurants (restaurant_id INT PRIMARY KEY, manager_id INT REFERENCES users)");
        execute("INSERT INTO restaurants VALUES (1,1)");
        execute("CREATE TABLE drivers (driver_id INT PRIMARY KEY, name TEXT, status TEXT, max_distance NUMERIC, driver_type TEXT NOT NULL)");
        try {
            String migration = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get("database-migrations/002_sprint3.sql")), java.nio.charset.StandardCharsets.UTF_8);
            execute(migration);
        } catch (java.io.IOException ex) { throw new SQLException(ex); }
        execute("INSERT INTO drivers (driver_id, name, status, max_distance, driver_type, distance_to_restaurant, average_speed, location_restaurant_id) VALUES "
            + "(1,'Near','Available',20,'Bicycle',1,10,1), (2,'Fast','Available',20,'Motorcycle',3,60,1), "
            + "(3,'Busy','Busy',20,'Car',0,100,1), (4,'Unavailable','Unavailable',20,'Car',0,100,1), "
            + "(5,'Too far','Available',1,'Bicycle',0,100,1), (6,'Unknown location','Available',20,'Car',NULL,100,1)");
        execute("CREATE TABLE orders (order_id INT PRIMARY KEY, user_id INT REFERENCES users, restaurant_id INT REFERENCES restaurants, driver_id INT REFERENCES drivers, status TEXT, delivery_distance NUMERIC)");
        execute("INSERT INTO orders VALUES (1,2,1,NULL,'Confirmed',5), (2,2,1,NULL,'Confirmed',5), "
            + "(3,2,1,NULL,'Confirmed',5), (4,2,1,NULL,'Ready',5), (5,2,1,NULL,'Pending',5)");
        execute("CREATE TABLE order_items (order_item_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, quantity INT NOT NULL)");
        execute("INSERT INTO order_items (order_id, quantity) VALUES (1,1),(2,1),(3,1),(4,1),(5,1)");
        execute("CREATE TABLE order_status_history (history_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, status TEXT)");
        execute("CREATE TABLE notifications (notification_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, message VARCHAR(500))");
    }
}
