import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Subject that notifies each audience interested in an order update. */
public final class OrderStatusSubject {
    private final List<OrderStatusObserver> observers = new ArrayList<OrderStatusObserver>();

    public OrderStatusSubject(NotificationService notifications) {
        register(new CustomerNotificationObserver(notifications));
        register(new RestaurantNotificationObserver(notifications));
        register(new DriverNotificationObserver(notifications));
    }

    public void register(OrderStatusObserver observer) { observers.add(observer); }
    public void remove(OrderStatusObserver observer) { observers.remove(observer); }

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

abstract class RoleNotificationObserver implements OrderStatusObserver {
    private final NotificationService notifications;
    private final String role;
    RoleNotificationObserver(NotificationService notifications, String role) {
        this.notifications = notifications;
        this.role = role;
    }
    public void update(Connection connection, int orderId, int recipientId, String message) throws SQLException {
        notifications.send(connection, orderId, recipientId, role, message);
    }
}

final class CustomerNotificationObserver extends RoleNotificationObserver {
    CustomerNotificationObserver(NotificationService notifications) { super(notifications, "Customer"); }
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return customer; }
}
final class RestaurantNotificationObserver extends RoleNotificationObserver {
    RestaurantNotificationObserver(NotificationService notifications) { super(notifications, "Restaurant"); }
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return restaurant; }
}
final class DriverNotificationObserver extends RoleNotificationObserver {
    DriverNotificationObserver(NotificationService notifications) { super(notifications, "Driver"); }
    public Integer recipient(Integer customer, Integer restaurant, Integer driver) { return driver; }
}
