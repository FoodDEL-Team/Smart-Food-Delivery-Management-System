import java.sql.*;

// Notifications are shown inside the application.
public class DatabaseNotificationService implements NotificationService {
    public void send(Connection connection, int orderId, String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT user_id FROM orders WHERE order_id=?")) {
            statement.setInt(1, orderId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Order not found while sending notification.");
                send(connection, orderId, result.getInt(1), "Customer", message);
            }
        }
    }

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
