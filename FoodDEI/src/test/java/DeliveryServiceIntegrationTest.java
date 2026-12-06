import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.sql.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

public class DeliveryServiceIntegrationTest {
    private static final String SCHEMA = "sprint3_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final User MANAGER = new User(1, "Manager", "manager@test", "Manager");
    private static final User NEAR_DRIVER = new User(7, "Near", "near@test", "Driver");
    private static final User FAST_DRIVER = new User(8, "Fast", "fast@test", "Driver");


    @Test
    void driverTypesFollowTheirLimits() {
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
    }

    @Test
    void assignDriversAndUpdateOrders() throws Exception {
        boolean created = false;
        try {
            try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
                s.execute("CREATE SCHEMA " + SCHEMA); created = true;
            }
            setup();
            NotificationService notificationMock = mock(NotificationService.class);
            DeliveryService service = new DeliveryService(DeliveryServiceIntegrationTest::open, notificationMock);
            reject(() -> service.assignDriver(null, 1, "Nearest Driver"));
            reject(() -> service.assignDriver(new User(2, "Customer", "c@test", "Customer"), 1, "Nearest Driver"));
            reject(() -> service.assignDriver(new User(3, "Other", "m@test", "Manager"), 1, "Nearest Driver"));
            reject(() -> service.assignDriver(MANAGER, 1, "Unknown"));
            reject(() -> service.assignDriver(MANAGER, 1, "Nearest Driver"));
            service.changeStatus(MANAGER, 1, "Preparing");
            service.changeStatus(MANAGER, 1, "Ready");
            reject(() -> service.changeDriverStatus(NEAR_DRIVER, 1, "Out for Delivery"));
            check(service.assignDriver(MANAGER, 1, "Nearest Driver") == 1, "Nearest available driver selected");
            check(scalar("SELECT driver_id FROM orders WHERE order_id=1") == 1, "Driver saved on order");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Busy'") == 1, "Driver becomes Busy");
            verify(notificationMock, times(3)).send(any(Connection.class), eq(1), anyInt(), anyString(), contains("assigned"));
            reject(() -> service.assignDriver(MANAGER, 1, "Nearest Driver"));
            check(service.assignDriver(MANAGER, 2, "Fastest Driver") == 2, "Fastest estimated trip selected");
            reject(() -> service.assignDriver(MANAGER, 3, "Nearest Driver"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=3 AND driver_id IS NULL") == 1, "No available driver leaves order unchanged");
            reject(() -> service.changeStatus(MANAGER, 1, "Out for Delivery"));
            reject(() -> service.changeDriverStatus(MANAGER, 1, "Out for Delivery"));
            reject(() -> service.changeDriverStatus(FAST_DRIVER, 1, "Out for Delivery"));
            reject(() -> service.changeDriverStatus(NEAR_DRIVER, 1, "Delivered"));
            service.changeDriverStatus(NEAR_DRIVER, 1, "Out for Delivery");
            reject(() -> service.changeStatus(MANAGER, 1, "Delivered"));
            service.changeDriverStatus(NEAR_DRIVER, 1, "Delivered");
            verify(notificationMock, times(3)).send(any(Connection.class), eq(1), anyInt(), anyString(), contains("Out for Delivery"));
            verify(notificationMock, times(3)).send(any(Connection.class), eq(1), anyInt(), anyString(), contains("Delivered"));
            check(scalar("SELECT count(*) FROM order_status_history WHERE order_id=1") == 4, "Status history saved");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Available'") == 1, "Delivered driver is available again");
            reject(() -> service.changeDriverStatus(NEAR_DRIVER, 1, "Delivered"));
            reject(() -> service.assignDriver(MANAGER, 1, "Nearest Driver"));
            reject(() -> service.assignDriver(MANAGER, 5, "Nearest Driver"));
            service.changeStatus(MANAGER, 5, "Confirmed");
            verify(notificationMock, times(2)).send(any(Connection.class), eq(5), anyInt(), anyString(), contains("Confirmed"));

            execute("UPDATE drivers SET status='Available' WHERE driver_id IN (1,2)");
            check(service.assignDriver(MANAGER, 3, "Fastest Driver") == 2, "Faster driver wins despite being farther away");
            execute("UPDATE drivers SET status='Unavailable'");
            execute("UPDATE drivers SET status='Available', average_speed=NULL WHERE driver_id=1");
            reject(() -> service.assignDriver(MANAGER, 4, "Fastest Driver"));

            execute("UPDATE drivers SET average_speed=10 WHERE driver_id=1");
            DeliveryService stored = new DeliveryService(DeliveryServiceIntegrationTest::open, new DatabaseNotificationService());
            execute("UPDATE orders SET driver_id=13, status='Out for Delivery' WHERE order_id=4");
            execute("UPDATE drivers SET status='Busy' WHERE driver_id=13");
            stored.assignDriver(MANAGER, 4, "Nearest Driver");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=13 AND status='Available'") == 1,
                    "Replacing an unlinked assignment releases the previous driver");

            NotificationService failing = (c, id, message) -> { throw new SQLException("Test notification failure"); };
            DeliveryService broken = new DeliveryService(DeliveryServiceIntegrationTest::open, failing);
            expectSqlFailure(() -> broken.changeDriverStatus(NEAR_DRIVER, 4, "Delivered"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=4 AND status='Out for Delivery'") == 1,
                    "Failed delivery notification rolls back the status");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Busy'") == 1,
                    "Failed delivery notification keeps the driver busy");
            stored.changeDriverStatus(NEAR_DRIVER, 4, "Delivered");
            check(scalar("SELECT count(*) FROM notifications WHERE order_id=4") == 6, "Order notifications persisted");

            expectSqlFailure(() -> broken.changeStatus(MANAGER, 5, "Preparing"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=5 AND status='Confirmed'") == 1, "Failed notification rolls back order status");
            check(scalar("SELECT count(*) FROM order_status_history WHERE order_id=5") == 1, "Failed notification rolls back history");
            service.changeStatus(MANAGER, 5, "Preparing");
            service.changeStatus(MANAGER, 5, "Ready");
            expectSqlFailure(() -> broken.assignDriver(MANAGER, 5, "Nearest Driver"));
            check(scalar("SELECT count(*) FROM orders WHERE order_id=5 AND driver_id IS NULL") == 1, "Failed notification rolls back assignment");
            check(scalar("SELECT count(*) FROM drivers WHERE driver_id=1 AND status='Available'") == 1, "Failed assignment rolls back driver status");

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
        assertThrows(IllegalArgumentException.class, operation::run);
    }
    private static void expectSqlFailure(Operation operation) throws Exception {
        assertThrows(SQLException.class, operation::run);
    }
    private static void check(boolean result, String message) {
        assertTrue(result, message);
    }
    private static void setup() throws SQLException {
        execute("CREATE TABLE users (user_id INT PRIMARY KEY, role TEXT NOT NULL)");
        execute("INSERT INTO users VALUES (1,'Manager'),(2,'Customer'),(3,'Manager'),"
                + "(7,'Driver'),(8,'Driver'),(9,'Driver'),(10,'Driver'),(11,'Driver'),(12,'Driver')");
        execute("CREATE TABLE restaurants (restaurant_id INT PRIMARY KEY, manager_id INT REFERENCES users)");
        execute("INSERT INTO restaurants VALUES (1,1)");
        execute("CREATE TABLE drivers (driver_id INT PRIMARY KEY, user_id INT, name TEXT, status TEXT, max_distance NUMERIC, "
                + "driver_type TEXT NOT NULL, distance_to_restaurant NUMERIC(8,2), average_speed NUMERIC(8,2), location_restaurant_id INT)");
        execute("INSERT INTO drivers (driver_id, name, status, max_distance, driver_type, distance_to_restaurant, average_speed, location_restaurant_id) VALUES "
            + "(1,'Near','Available',20,'Bicycle',1,10,1), (2,'Fast','Available',20,'Motorcycle',3,60,1), "
            + "(3,'Busy','Busy',20,'Car',0,100,1), (4,'Unavailable','Unavailable',20,'Car',0,100,1), "
                + "(5,'Too far','Available',1,'Bicycle',0,100,1), (6,'Unknown location','Available',20,'Car',NULL,100,1), "
                + "(13,'Unlinked','Available',20,'Car',0,100,1)");
        execute("UPDATE drivers SET user_id=driver_id+6 WHERE driver_id BETWEEN 1 AND 6");
        execute("CREATE TABLE orders (order_id INT PRIMARY KEY, user_id INT REFERENCES users, restaurant_id INT REFERENCES restaurants, driver_id INT REFERENCES drivers, status TEXT, delivery_distance NUMERIC)");
        execute("INSERT INTO orders VALUES (1,2,1,NULL,'Confirmed',5), (2,2,1,NULL,'Ready',5), "
            + "(3,2,1,NULL,'Ready',5), (4,2,1,NULL,'Ready',5), (5,2,1,NULL,'Pending',5)");
        execute("CREATE TABLE order_items (order_item_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, quantity INT NOT NULL)");
        execute("INSERT INTO order_items (order_id, quantity) VALUES (1,1),(2,1),(3,1),(4,1),(5,1)");
        execute("CREATE TABLE order_status_history (history_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, status TEXT)");
        execute("CREATE TABLE notifications (notification_id SERIAL PRIMARY KEY, order_id INT REFERENCES orders, recipient_user_id INT REFERENCES users(user_id), recipient_role VARCHAR(20), message VARCHAR(500))");
    }
}
