import java.sql.*;

// Notifications are shown inside the application.
public class DatabaseNotificationService implements NotificationService {
    public void send(Connection connection, int orderId, String message) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO notifications (order_id, message) VALUES (?, ?)")) {
            statement.setInt(1, orderId);
            statement.setString(2, message);
            statement.executeUpdate();
        }
    }
}
