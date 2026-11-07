import java.sql.*;

// Notifications are shown inside the application.
/**
 * Stores recipient notifications using the caller's JDBC connection and transaction. This service does not send email or commit the connection.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DatabaseNotificationService implements NotificationService {
    /**
     * Stores or delivers an order notification using the supplied JDBC connection and the selected notification implementation.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    public void send(Connection connection, int orderId, String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT user_id FROM orders WHERE order_id=?")) {
            statement.setInt(1, orderId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Order not found while sending notification.");
                send(connection, orderId, result.getInt(1), "Customer", message);
            }
        }
    }

    /**
     * Stores or delivers an order notification using the supplied JDBC connection and the selected notification implementation.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param recipientUserId database user identifier of the notification recipient
     * @param recipientRole notification audience role
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    @Override
    public void send(Connection connection, int orderId, int recipientUserId, String recipientRole,
                     String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO notifications (order_id, recipient_user_id, recipient_role, message) VALUES (?, ?, ?, ?)")) {
            statement.setInt(1, orderId); statement.setInt(2, recipientUserId);
            statement.setString(3, recipientRole); statement.setString(4, message);
            statement.executeUpdate();
        }
    }
}
