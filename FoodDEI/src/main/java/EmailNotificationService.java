import jakarta.mail.MessagingException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Stores each in-app notification and emails it when SMTP is configured. */
public class EmailNotificationService implements NotificationService {
    private final EmailService emailService;
    private final DatabaseNotificationService databaseNotifications = new DatabaseNotificationService();

    public EmailNotificationService() {
        this(new EmailService());
    }

    public EmailNotificationService(EmailService emailService) {
        this.emailService = emailService;
    }

    @Override
    public void send(Connection connection, int orderId, String message) throws SQLException {
        databaseNotifications.send(connection, orderId, message);
        if (emailService == null) {
            return;
        }

        String recipient = null;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT u.email FROM users u JOIN orders o ON o.user_id = u.user_id WHERE o.order_id = ?")) {
            statement.setInt(1, orderId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) recipient = result.getString(1);
            }
        }
        if (recipient == null || recipient.trim().isEmpty()) {
            markLatestNotification(connection, orderId, "Failed");
            return;
        }

        try {
            emailService.sendEmail(recipient, "Food Delivery Order Update", message);
            markLatestNotification(connection, orderId, "Sent");
        } catch (MessagingException ex) {
            // Keep the order operation and in-app notification available when SMTP is down.
            markLatestNotification(connection, orderId, "Failed");
        }
    }

    private void markLatestNotification(Connection connection, int orderId, String status) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE notifications SET status = ? WHERE notification_id = "
                        + "(SELECT MAX(notification_id) FROM notifications WHERE order_id = ?)")) {
            statement.setString(1, status);
            statement.setInt(2, orderId);
            statement.executeUpdate();
        }
    }
}
