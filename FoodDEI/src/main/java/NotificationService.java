import java.sql.Connection;
import java.sql.SQLException;

public interface NotificationService {
    void send(Connection connection, int orderId, String message) throws SQLException;

    /** Send an order notification to a specific application's signed-in user. */
    default void send(Connection connection, int orderId, int recipientUserId, String recipientRole,
                      String message) throws SQLException {
        send(connection, orderId, message);
    }
}
