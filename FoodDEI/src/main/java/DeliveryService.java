import java.math.BigDecimal;
import java.sql.*;

public class DeliveryService {
    private final OrderService.ConnectionSource connections;
    private final NotificationService notifications;

    public DeliveryService() {
        this(DBConnection::connect, new DatabaseNotificationService());
    }

    public DeliveryService(OrderService.ConnectionSource connections, NotificationService notifications) {
        this.connections = connections;
        this.notifications = notifications;
    }

    public int assignDriver(User manager, int orderId, String strategy) throws SQLException {
        requireManager(manager);
        if (!"Nearest Driver".equals(strategy) && !"Fastest Driver".equals(strategy))
            throw new IllegalArgumentException("Select a driver strategy.");
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                String status = lockOrder(c, manager, orderId);
                if (!"Confirmed".equals(status) && !"Preparing".equals(status) && !"Ready".equals(status))
                    throw new IllegalArgumentException("Confirm the order before assigning a driver.");
                BigDecimal orderDistance;
                int restaurantId;
                try (PreparedStatement s = c.prepareStatement("SELECT driver_id, delivery_distance, restaurant_id FROM orders WHERE order_id=?")) {
                    s.setInt(1, orderId);
                    try (ResultSet r = s.executeQuery()) {
                        r.next();
                        if (r.getObject("driver_id") != null)
                            throw new IllegalArgumentException("This order already has a driver.");
                        orderDistance = r.getBigDecimal("delivery_distance");
                        if (orderDistance == null)
                            throw new IllegalArgumentException("Set the delivery distance before assigning a driver.");
                        restaurantId = r.getInt("restaurant_id");
                    }
                }
                int orderUnits;
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT COALESCE(SUM(quantity), 0) FROM order_items WHERE order_id=?")) {
                    s.setInt(1, orderId);
                    try (ResultSet r = s.executeQuery()) { r.next(); orderUnits = r.getInt(1); }
                }
                int selected = 0;
                String name = "";
                double best = Double.MAX_VALUE;
                // Lock available drivers so two orders cannot reserve the same driver.
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT driver_id, name, driver_type, distance_to_restaurant, average_speed, max_distance FROM drivers "
                        + "WHERE status='Available' AND distance_to_restaurant IS NOT NULL "
                        + "AND location_restaurant_id=? ORDER BY driver_id FOR UPDATE")) {
                    s.setInt(1, restaurantId);
                    try (ResultSet r = s.executeQuery()) {
                        while (r.next()) {
                            BigDecimal toRestaurant = r.getBigDecimal("distance_to_restaurant");
                            DriverType type = DriverType.named(r.getString("driver_type"));
                            if (!type.canDeliver(orderDistance, orderUnits, r.getBigDecimal("max_distance"), toRestaurant))
                                continue;
                            double score = toRestaurant.doubleValue();
                            if ("Fastest Driver".equals(strategy)) {
                                double speed = r.getDouble("average_speed");
                                if (speed <= 0) continue;
                                score = (score + orderDistance.doubleValue()) / speed;
                            }
                            if (score < best) {
                                best = score;
                                selected = r.getInt("driver_id");
                                name = r.getString("name");
                            }
                        }
                    }
                }
                if (selected == 0)
                    throw new IllegalArgumentException("No available driver meets this order's distance, capacity, and range requirements.");
                try (PreparedStatement s = c.prepareStatement("UPDATE drivers SET status='Busy' WHERE driver_id=?")) {
                    s.setInt(1, selected); s.executeUpdate();
                }
                try (PreparedStatement s = c.prepareStatement("UPDATE orders SET driver_id=? WHERE order_id=?")) {
                    s.setInt(1, selected); s.setInt(2, orderId); s.executeUpdate();
                }
                notifications.send(c, orderId, "Driver " + name + " has been assigned to your order #" + orderId + ".");
                c.commit();
                return selected;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    public void changeStatus(User manager, int orderId, String next) throws SQLException {
        requireManager(manager);
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                String current = lockOrder(c, manager, orderId);
                String expected = "";
                if ("Pending".equals(current)) expected = "Confirmed";
                if ("Confirmed".equals(current)) expected = "Preparing";
                if ("Preparing".equals(current)) expected = "Ready";
                if ("Ready".equals(current)) expected = "Out for Delivery";
                if ("Out for Delivery".equals(current)) expected = "Delivered";
                if (expected.isEmpty() || !expected.equals(next))
                    throw new IllegalArgumentException("Follow the order stages: Pending, Confirmed, Preparing, Ready, Out for Delivery, Delivered.");
                Integer driver;
                try (PreparedStatement s = c.prepareStatement("SELECT driver_id FROM orders WHERE order_id=?")) {
                    s.setInt(1, orderId);
                    try (ResultSet r = s.executeQuery()) { r.next(); driver = (Integer) r.getObject(1); }
                }
                if ("Out for Delivery".equals(next) && driver == null)
                    throw new IllegalArgumentException("Assign a driver before sending the order out.");
                try (PreparedStatement s = c.prepareStatement("UPDATE orders SET status=? WHERE order_id=?")) {
                    s.setString(1, next); s.setInt(2, orderId); s.executeUpdate();
                }
                try (PreparedStatement s = c.prepareStatement("INSERT INTO order_status_history (order_id, status) VALUES (?, ?)")) {
                    s.setInt(1, orderId); s.setString(2, next); s.executeUpdate();
                }
                if ("Delivered".equals(next) && driver != null) {
                    try (PreparedStatement s = c.prepareStatement("UPDATE drivers SET status='Available' WHERE driver_id=?")) {
                        s.setInt(1, driver); s.executeUpdate();
                    }
                }
                notifications.send(c, orderId, "Order #" + orderId + " status: " + next + ".");
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    private String lockOrder(Connection c, User manager, int orderId) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "SELECT o.status FROM orders o JOIN restaurants r ON o.restaurant_id=r.restaurant_id "
                + "WHERE o.order_id=? AND r.manager_id=? FOR UPDATE OF o")) {
            s.setInt(1, orderId); s.setInt(2, manager.getUserId());
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Select an order from your restaurant.");
                return r.getString(1);
            }
        }
    }

    private void requireManager(User user) {
        if (user == null || !"Manager".equals(user.getRole()))
            throw new IllegalArgumentException("Sign in as a manager to manage deliveries.");
    }
}
