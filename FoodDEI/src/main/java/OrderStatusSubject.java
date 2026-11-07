import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Subject that notifies each audience interested in an order update. */
/**
 * Maintains registered role observers, resolves order participants from the database, and delivers each update to observers with a nonnull recipient.
 *
 * @since 0.0.1-SNAPSHOT
 */
public final class OrderStatusSubject {
    /**
     * Registered audiences notified for each order update.
     */
    private final List<OrderStatusObserver> observers = new ArrayList<OrderStatusObserver>();

    /**
     * Creates the OrderStatusSubject instance using the supplied collaborators and stored values.
     *
     * @param notifications notification implementation receiving order updates
     */
    public OrderStatusSubject(NotificationService notifications) {
        register(new CustomerNotificationObserver(notifications));
        register(new RestaurantNotificationObserver(notifications));
        register(new DriverNotificationObserver(notifications));
    }

    /**
     * Adds an observer to the subject's notification list.
     *
     * @param observer observer to register or remove
     */
    public void register(OrderStatusObserver observer) { observers.add(observer); }
    /**
     * Removes an observer from the subject's notification list.
     *
     * @param observer observer to register or remove
     */
    public void remove(OrderStatusObserver observer) { observers.remove(observer); }

    /**
     * Resolves customer, restaurant manager and linked driver recipients, then updates registered observers with nonnull recipients.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    public void notifyStatus(Connection connection, int orderId, String message) throws SQLException {
        String sql = "SELECT o.user_id, r.manager_id, d.user_id FROM orders o "
                + "JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                + "LEFT JOIN drivers d ON d.driver_id=o.driver_id WHERE o.order_id=?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, orderId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Order not found while sending notifications.");
                Integer customer = (Integer) result.getObject(1);
                Integer restaurant = (Integer) result.getObject(2);
                Integer driver = (Integer) result.getObject(3);
                for (OrderStatusObserver observer : observers) {
                    Integer recipient = observer.recipient(customer, restaurant, driver);
                    if (recipient != null) observer.update(connection, orderId, recipient, message);
                }
            }
        }
    }
}

/**
 * Delegates a resolved user notification to NotificationService together with the observer's recipient role.
 *
 * @since 0.0.1-SNAPSHOT
 */
abstract class RoleNotificationObserver implements OrderStatusObserver {
    /**
     * Notification implementation used to deliver order updates.
     */
    private final NotificationService notifications;
    /**
     * Stored application or observer audience role.
     */
    private final String role;
    /**
     * Creates the RoleNotificationObserver instance using the supplied collaborators and stored values.
     *
     * @param notifications notification implementation receiving order updates
     * @param role application role or selected registration role
     */
    RoleNotificationObserver(NotificationService notifications, String role) {
        this.notifications = notifications;
        this.role = role;
    }
    /**
     * Delegates the order update to NotificationService for this observer's recipient and role.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param recipientId resolved recipient user identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    public void update(Connection connection, int orderId, int recipientId, String message) throws SQLException {
        notifications.send(connection, orderId, recipientId, role, message);
    }
}

/**
 * Selects the ordering customer as the recipient of an order update.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class CustomerNotificationObserver extends RoleNotificationObserver {
    /**
     * Creates the CustomerNotificationObserver instance using the supplied collaborators and stored values.
     *
     * @param notifications notification implementation receiving order updates
     */
    CustomerNotificationObserver(NotificationService notifications) { super(notifications, "Customer"); }
    /**
     * Selects this observer's audience user identifier from the supplied order participants.
     *
     * @param customer signed in customer performing the operation
     * @param restaurant restaurant display name
     * @param driver signed in driver whose deliveries are displayed
     * @return the audience user identifier, or null when no recipient is available
     */
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return customer; }
}
/**
 * Selects the restaurant manager as the recipient and labels notifications with the Restaurant audience role.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class RestaurantNotificationObserver extends RoleNotificationObserver {
    /**
     * Creates the RestaurantNotificationObserver instance using the supplied collaborators and stored values.
     *
     * @param notifications notification implementation receiving order updates
     */
    RestaurantNotificationObserver(NotificationService notifications) { super(notifications, "Restaurant"); }
    /**
     * Selects this observer's audience user identifier from the supplied order participants.
     *
     * @param customer signed in customer performing the operation
     * @param restaurant restaurant display name
     * @param driver signed in driver whose deliveries are displayed
     * @return the audience user identifier, or null when no recipient is available
     */
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return restaurant; }
}
/**
 * Selects the assigned driver's linked user as the recipient. A missing user link results in no driver notification.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class DriverNotificationObserver extends RoleNotificationObserver {
    /**
     * Creates the DriverNotificationObserver instance using the supplied collaborators and stored values.
     *
     * @param notifications notification implementation receiving order updates
     */
    DriverNotificationObserver(NotificationService notifications) { super(notifications, "Driver"); }
    /**
     * Selects this observer's audience user identifier from the supplied order participants.
     *
     * @param customer signed in customer performing the operation
     * @param restaurant restaurant display name
     * @param driver signed in driver whose deliveries are displayed
     * @return the audience user identifier, or null when no recipient is available
     */
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return driver; }
}
