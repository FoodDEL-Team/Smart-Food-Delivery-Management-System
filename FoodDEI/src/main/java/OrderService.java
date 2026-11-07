import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.Clock;
import java.util.*;

/** Validates orders against current catalog data and persists each operation atomically. */
/**
 * Validates customer order requests and atomically stores orders, item snapshots, pending cash payments, history and notifications. It also lists and conditionally cancels the customer's orders.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class OrderService {
    /**
     * Supplies a JDBC connection to services. Implementations allow the application connection or an isolated test connection to be injected.
     *
     * @since 0.0.1-SNAPSHOT
     */
    public interface ConnectionSource { /**
     * Supplies a JDBC connection for the calling service operation.
     *
     * @return a JDBC connection owned by the caller
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    Connection open() throws SQLException; }
    /**
     * JDBC connection provider injected into this service.
     */
    private final ConnectionSource connections;
    /**
     * Notification implementation used to deliver order updates.
     */
    private final NotificationService notifications;
    /**
     * Observer subject used to notify order participants.
     */
    private final OrderStatusSubject statusSubject;
    /**
     * Clock used to check future scheduled delivery times.
     */
    private final Clock clock;
    /**
     * Creates the OrderService instance with its default application configuration.
     */
    public OrderService() { this(DBConnection::connect, new EmailNotificationService(), Clock.systemDefaultZone()); }
    /**
     * Creates the OrderService instance using the supplied collaborators and stored values.
     *
     * @param connections connection source used for JDBC access
     */
    public OrderService(ConnectionSource connections) { this(connections, new DatabaseNotificationService(), Clock.systemDefaultZone()); }
    /**
     * Creates the OrderService instance using the supplied collaborators and stored values.
     *
     * @param connections connection source used for JDBC access
     * @param notifications notification implementation receiving order updates
     */
    public OrderService(ConnectionSource connections, NotificationService notifications) {
        this(connections, notifications, Clock.systemDefaultZone());
    }
    /**
     * Creates the OrderService instance using the supplied collaborators and stored values.
     *
     * @param connections connection source used for JDBC access
     * @param notifications notification implementation receiving order updates
     * @param clock clock used to validate scheduled order times
     */
    public OrderService(ConnectionSource connections, NotificationService notifications, Clock clock) {
        this.connections = connections;
        this.notifications = notifications;
        this.statusSubject = new OrderStatusSubject(notifications);
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    /**
     * Holds the immutable values returned by a customer order listing, including type, schedule, pricing, payment state and monetary totals.
     *
     * @since 0.0.1-SNAPSHOT
     */
    public static final class OrderSummary {
        /**
         * Stored id value used by OrderSummary.
         */
        public final int id;
        /**
         * Stored restaurant, status, address, payment status, pricing strategy, order type values represented by this order summary.
         */
        public final String restaurant, status, address, paymentStatus, pricingStrategy, orderType;
        /**
         * Stored scheduled for value used by OrderSummary.
         */
        public final Timestamp scheduledFor;
        /**
         * Stored total, delivery fee, discount values represented by this order summary.
         */
        public final BigDecimal total, deliveryFee, discount;
        /**
         * Creates the OrderSummary instance using the supplied collaborators and stored values.
         *
         * @param id database identifier represented by this value object
         * @param restaurant restaurant display name
         * @param status status value to record
         * @param address delivery address supplied by the customer
         * @param total final bill amount
         * @param deliveryFee stored delivery fee
         * @param discount fractional discount applied to the amount before discount
         * @param paymentStatus stored payment status
         * @param pricingStrategy stored pricing strategy name
         * @param orderType order type policy to apply
         * @param scheduledFor future local delivery time for a Scheduled order, otherwise null
         */
        public OrderSummary(int id, String restaurant, String status, String address, BigDecimal total,
                            BigDecimal deliveryFee, BigDecimal discount, String paymentStatus, String pricingStrategy,
                            String orderType, Timestamp scheduledFor) {
            this.id = id; this.restaurant = restaurant; this.status = status;
            this.address = address; this.total = total; this.deliveryFee = deliveryFee;
            this.discount = discount; this.paymentStatus = paymentStatus; this.pricingStrategy = pricingStrategy;
            this.orderType = orderType; this.scheduledFor = scheduledFor;
        }
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone) throws SQLException {
        return placeOrder(customer, restaurantId, quantities, address, deliveryZone, "Normal Pricing", OrderType.standard());
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @param pricingName supported pricing strategy name
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone, String pricingName) throws SQLException {
        return placeOrder(customer, restaurantId, quantities, address, deliveryZone, pricingName, OrderType.standard());
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @param pricingName supported pricing strategy name
     * @param orderTypeName supported order type name
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone, String pricingName, String orderTypeName) throws SQLException {
        return placeOrder(customer, restaurantId, quantities, address, deliveryZone, pricingName,
                OrderType.named(orderTypeName), null);
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @param pricingName supported pricing strategy name
     * @param orderType order type policy to apply
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone, String pricingName, OrderType orderType) throws SQLException {
        return placeOrder(customer, restaurantId, quantities, address, deliveryZone, pricingName, orderType, null);
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @param pricingName supported pricing strategy name
     * @param orderTypeName supported order type name
     * @param scheduledFor future local delivery time for a Scheduled order, otherwise null
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone, String pricingName, String orderTypeName,
                          LocalDateTime scheduledFor) throws SQLException {
        return placeOrder(customer, restaurantId, quantities, address, deliveryZone, pricingName,
                OrderType.named(orderTypeName), scheduledFor);
    }

    /**
     * Validates and places an order, including its item snapshots, pending cash payment, initial history and notifications, as one transaction.
     *
     * <p>Omitted policy arguments use Standard order type and Normal Pricing.
     * A distance based delivery fee and promotional discount are finalized when
     * the manager supplies delivery distance.</p>
     *
     * @param customer signed in customer performing the operation
     * @param restaurantId restaurant database identifier
     * @param quantities menu item identifiers mapped to positive whole quantities
     * @param address delivery address supplied by the customer
     * @param deliveryZone customer delivery area matched against the restaurant zone
     * @param pricingName supported pricing strategy name
     * @param orderType order type policy to apply
     * @param scheduledFor future local delivery time for a Scheduled order, otherwise null
     * @return the generated order identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public int placeOrder(User customer, int restaurantId, Map<Integer, Integer> quantities,
                          String address, String deliveryZone, String pricingName, OrderType orderType,
                          LocalDateTime scheduledFor) throws SQLException {
        requireCustomer(customer);
        PricingStrategy pricing = PricingStrategy.named(pricingName);
        if (orderType == null) throw new IllegalArgumentException("Select an order type.");
        if (orderType.requiresScheduledTime() && (scheduledFor == null || !scheduledFor.isAfter(LocalDateTime.now(clock))))
            throw new IllegalArgumentException("Scheduled orders require a future delivery time.");
        if (!orderType.requiresScheduledTime() && scheduledFor != null)
            throw new IllegalArgumentException("Only scheduled orders can have a scheduled delivery time.");
        if (quantities == null || quantities.isEmpty())
            throw new IllegalArgumentException("Add at least one item to your order.");
        Map<Integer, Integer> items = new TreeMap<Integer, Integer>();
        for (Map.Entry<Integer, Integer> entry : quantities.entrySet()) {
            if (entry.getKey() == null || entry.getKey() <= 0 || entry.getValue() == null || entry.getValue() <= 0)
                throw new IllegalArgumentException("Quantities must be positive whole numbers.");
            items.put(entry.getKey(), entry.getValue());
        }
        String validAddress = validateAddress(address);
        if (deliveryZone == null || deliveryZone.trim().isEmpty())
            throw new IllegalArgumentException("Enter your delivery area.");
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                BigDecimal minimum;
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT delivery_zone, minimum_order, is_open FROM restaurants WHERE restaurant_id = ? FOR SHARE")) {
                    s.setInt(1, restaurantId);
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next() || !r.getBoolean("is_open"))
                            throw new IllegalArgumentException("This restaurant is no longer open.");
                        if (!normalizeZone(r.getString("delivery_zone")).equals(normalizeZone(deliveryZone)))
                            throw new IllegalArgumentException("This restaurant does not deliver to your area.");
                        minimum = r.getBigDecimal("minimum_order");
                    }
                }
                Map<Integer, BigDecimal> prices = new LinkedHashMap<Integer, BigDecimal>();
                BigDecimal total = new BigDecimal("0.00");
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT price, is_available FROM menu_items WHERE item_id = ? AND restaurant_id = ? FOR SHARE")) {
                    for (Map.Entry<Integer, Integer> item : items.entrySet()) {
                        s.setInt(1, item.getKey()); s.setInt(2, restaurantId);
                        try (ResultSet r = s.executeQuery()) {
                            if (!r.next() || !r.getBoolean("is_available"))
                                throw new IllegalArgumentException("An item is unavailable or does not belong to this restaurant. Refresh the menu.");
                            BigDecimal price = r.getBigDecimal("price");
                            prices.put(item.getKey(), price);
                            total = total.add(price.multiply(BigDecimal.valueOf(item.getValue())));
                        }
                    }
                }
                if (total.compareTo(minimum) < 0)
                    throw new IllegalArgumentException("The minimum order value is " + minimum.toPlainString() + ".");
                BigDecimal initialDeliveryFee = orderType.additionalDeliveryFee();
                BigDecimal initialTotal = total.add(initialDeliveryFee).setScale(2, java.math.RoundingMode.HALF_UP);
                if (initialTotal.compareTo(new BigDecimal("99999999.99")) > 0)
                    throw new IllegalArgumentException("The order total is too large.");
                int orderId;
                try (PreparedStatement s = c.prepareStatement(
                        "INSERT INTO orders (user_id, restaurant_id, status, delivery_address, total_amount, food_subtotal, pricing_strategy, delivery_distance, order_type, scheduled_for, delivery_fee) "
                        + "VALUES (?, ?, 'Pending', ?, ?, ?, ?, NULL, ?, ?, ?) RETURNING order_id")) {
                    s.setInt(1, customer.getUserId()); s.setInt(2, restaurantId);
                    s.setString(3, validAddress); s.setBigDecimal(4, initialTotal); s.setBigDecimal(5, total);
                    s.setString(6, pricing.getName());
                    s.setString(7, orderType.getName());
                    s.setTimestamp(8, scheduledFor == null ? null : Timestamp.valueOf(scheduledFor));
                    s.setBigDecimal(9, initialDeliveryFee);
                    try (ResultSet r = s.executeQuery()) { r.next(); orderId = r.getInt(1); }
                }
                try (PreparedStatement s = c.prepareStatement(
                        "INSERT INTO order_items (order_id, item_id, quantity, price_at_order) VALUES (?, ?, ?, ?)")) {
                    for (Map.Entry<Integer, Integer> item : items.entrySet()) {
                        s.setInt(1, orderId); s.setInt(2, item.getKey()); s.setInt(3, item.getValue());
                        s.setBigDecimal(4, prices.get(item.getKey())); s.addBatch();
                    }
                    s.executeBatch();
                }
                try (PreparedStatement s = c.prepareStatement(
                        "INSERT INTO payments (order_id, method, amount, status) VALUES (?, 'Cash', ?, 'Pending')")) {
                    s.setInt(1, orderId); s.setBigDecimal(2, initialTotal); s.executeUpdate();
                }
                recordStatus(c, orderId, "Pending");
                c.commit();
                return orderId;
            } catch (SQLException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            }
        }
    }

    /**
     * Changes only the owning customer's Pending order to Cancelled and records its history and notifications atomically.
     *
     * @param customer signed in customer performing the operation
     * @param orderId order database identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public void cancelOrder(User customer, int orderId) throws SQLException {
        requireCustomer(customer);
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                // Conditional update serializes cancellation with any concurrent preparation update.
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE orders SET status = 'Cancelled' WHERE order_id = ? AND user_id = ? AND status = 'Pending'")) {
                    s.setInt(1, orderId); s.setInt(2, customer.getUserId());
                    if (s.executeUpdate() != 1)
                        throw new IllegalArgumentException("Only your own Pending orders can be cancelled. Refresh your orders.");
                }
                recordStatus(c, orderId, "Cancelled");
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                try { c.rollback(); } catch (SQLException rollback) { ex.addSuppressed(rollback); }
                throw ex;
            }
        }
    }

    /**
     * Loads the signed in customer's orders with pricing, type, schedule and payment information, newest first.
     *
     * @param customer signed in customer performing the operation
     * @return customer order summaries in descending creation order
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    public List<OrderSummary> listOrders(User customer) throws SQLException {
        requireCustomer(customer);
        List<OrderSummary> orders = new ArrayList<OrderSummary>();
        try (Connection c = connections.open(); PreparedStatement s = c.prepareStatement(
                "SELECT o.order_id, r.name, o.status, o.delivery_address, o.total_amount, o.delivery_fee, o.discount_amount, p.status, o.pricing_strategy, o.order_type, o.scheduled_for "
                + "FROM orders o JOIN restaurants r ON r.restaurant_id = o.restaurant_id LEFT JOIN payments p ON p.order_id=o.order_id "
                + "WHERE o.user_id = ? ORDER BY o.created_at DESC, o.order_id DESC")) {
            s.setInt(1, customer.getUserId());
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) orders.add(new OrderSummary(r.getInt(1), r.getString(2), r.getString(3), r.getString(4),
                        r.getBigDecimal(5), r.getBigDecimal(6), r.getBigDecimal(7), r.getString(8), r.getString(9),
                        r.getString(10), r.getTimestamp(11)));
            }
        }
        return orders;
    }

    /**
     * Rejects callers who are not signed in with the Customer role.
     *
     * @param user user whose role or notification scope is used
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    private static void requireCustomer(User user) {
        if (user == null || !"Customer".equals(user.getRole()))
            throw new IllegalArgumentException("Sign in as a customer to manage orders.");
    }
    /**
     * Trims and validates a 5 to 255 character address containing a letter and no control characters.
     *
     * @param address delivery address supplied by the customer
     * @return the trimmed valid address
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    static String validateAddress(String address) {
        String value = address == null ? "" : address.trim();
        if (value.length() < 5 || value.length() > 255 || value.codePoints().noneMatch(Character::isLetter)
                || value.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Enter a valid delivery address (5-255 characters, including street/building details).");
        return value;
    }
    /**
     * Trims, collapses whitespace and lowercases a delivery area using Locale.ROOT; null becomes an empty string.
     *
     * @param zone delivery area to normalize
     * @return the normalized area string
     */
    private static String normalizeZone(String zone) {
        return zone == null ? "" : zone.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
    /**
     * Inserts a status history row and notifies the order participants on the same connection.
     *
     * @param c active JDBC connection
     * @param id database identifier represented by this value object
     * @param status status value to record
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    private void recordStatus(Connection c, int id, String status) throws SQLException {
        try (PreparedStatement s = c.prepareStatement("INSERT INTO order_status_history (order_id, status) VALUES (?, ?)")) {
            s.setInt(1, id); s.setString(2, status); s.executeUpdate();
        }
        statusSubject.notifyStatus(c, id, "Order #" + id + " status: " + status + ".");
    }
}
