import java.math.BigDecimal;
import java.sql.*;

/**
 * Coordinates manager delivery operations with row locking and transactions. It calculates the final bill, assigns an eligible driver, enforces lifecycle transitions and generates notifications.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DeliveryService {
    /**
     * JDBC connection provider injected into this service.
     */
    private final OrderService.ConnectionSource connections;
    /**
     * Notification implementation used to deliver order updates.
     */
    private final NotificationService notifications;
    /**
     * Observer subject used to notify order participants.
     */
    private final OrderStatusSubject statusSubject;

    /**
     * Creates the DeliveryService instance with its default application configuration.
     */
    public DeliveryService() {
        this(DBConnection::connect, new EmailNotificationService());
    }

    /**
     * Creates the DeliveryService instance using the supplied collaborators and stored values.
     *
     * @param connections connection source used for JDBC access
     * @param notifications notification implementation receiving order updates
     */
    public DeliveryService(OrderService.ConnectionSource connections, NotificationService notifications) {
        this.connections = connections;
        this.notifications = notifications;
        this.statusSubject = new OrderStatusSubject(notifications);
    }

    /**
     * Sets distance and recalculates the delivery fee, discount, final bill and pending payment before driver assignment.
     *
     * @param manager signed in manager performing the operation
     * @param orderId order database identifier
     * @param distance delivery distance in kilometres for delivery operations or pricing calculations
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public void setDistance(User manager, int orderId, BigDecimal distance) throws SQLException {
        requireManager(manager);
        if (distance == null || distance.signum() < 0 || distance.compareTo(new BigDecimal("999999.99")) > 0)
            throw new IllegalArgumentException("Enter a valid delivery distance.");
        try { distance = distance.setScale(2, java.math.RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw new IllegalArgumentException("Use up to two decimal places for the distance."); }
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                BigDecimal subtotal;
                String pricingName;
                String orderTypeName;
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT o.food_subtotal, o.pricing_strategy, o.order_type FROM orders o JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                        + "WHERE o.order_id=? AND r.manager_id=? AND o.driver_id IS NULL AND o.status IN ('Pending','Confirmed','Preparing','Ready') FOR UPDATE OF o")) {
                    s.setInt(1, orderId); s.setInt(2, manager.getUserId());
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new IllegalArgumentException("Set the distance before assigning a driver.");
                        subtotal = r.getBigDecimal(1); pricingName = r.getString(2); orderTypeName = r.getString(3);
                    }
                }
                OrderType orderType = OrderType.named(orderTypeName);
                BigDecimal fee = PricingStrategy.deliveryCharge(pricingName, distance).add(orderType.additionalDeliveryFee());
                BigDecimal total = PricingStrategy.named(pricingName).calculate(subtotal, distance, orderType.additionalDeliveryFee());
                BigDecimal discount = PricingStrategy.discount(pricingName, subtotal, fee);
                if (total.compareTo(new BigDecimal("99999999.99")) > 0)
                    throw new IllegalArgumentException("The final bill is too large.");
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE orders SET delivery_distance=?, delivery_fee=?, discount_amount=?, total_amount=? WHERE order_id=?")) {
                    s.setBigDecimal(1, distance); s.setBigDecimal(2, fee); s.setBigDecimal(3, discount);
                    s.setBigDecimal(4, total); s.setInt(5, orderId); s.executeUpdate();
                }
                try (PreparedStatement s = c.prepareStatement("UPDATE payments SET amount=? WHERE order_id=? AND status='Pending'")) {
                    s.setBigDecimal(1, total); s.setInt(2, orderId);
                    if (s.executeUpdate() != 1)
                        throw new IllegalArgumentException("This order has no pending cash payment. Refresh the orders.");
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback(); throw ex;
            }
        }
    }

    /**
     * Locks the order and available candidate drivers, selects the best eligible driver, marks the driver Busy and notifies participants.
     *
     * @param manager signed in manager performing the operation
     * @param orderId order database identifier
     * @param strategy supported driver assignment strategy name
     * @return the selected driver identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int assignDriver(User manager, int orderId, String strategy) throws SQLException {
        requireManager(manager);
        DriverAssignmentStrategy assignment = DriverAssignmentStrategy.named(strategy);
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
                            double score = assignment.score(toRestaurant, orderDistance, r.getBigDecimal("average_speed"));
                            if (Double.isInfinite(score)) continue;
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
                statusSubject.notifyStatus(c, orderId, "Driver " + name + " has been assigned to your order #" + orderId + ".");
                c.commit();
                return selected;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    /**
     * Advances a managed order by exactly one permitted lifecycle stage, records history and notifications, and releases its driver on delivery.
     *
     * @param manager signed in manager performing the operation
     * @param orderId order database identifier
     * @param next requested next lifecycle status
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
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
                statusSubject.notifyStatus(c, orderId, "Order #" + orderId + " status: " + next + ".");
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            }
        }
    }

    /**
     * Locks an order owned by the manager's restaurant and reads its current lifecycle status.
     *
     * @param c active JDBC connection
     * @param manager signed in manager performing the operation
     * @param orderId order database identifier
     * @return the locked order's current status
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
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

    /**
     * Rejects callers who are not signed in with the Manager role.
     *
     * @param user user whose role or notification scope is used
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    private void requireManager(User user) {
        if (user == null || !"Manager".equals(user.getRole()))
            throw new IllegalArgumentException("Sign in as a manager to manage deliveries.");
    }
}
