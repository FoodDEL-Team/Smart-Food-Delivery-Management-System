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
        Integer recipientId = null;
        try (PreparedStatement statement = connection.prepareStatement("SELECT user_id FROM orders WHERE order_id=?")) {
            statement.setInt(1, orderId);
            try (ResultSet result = statement.executeQuery()) { if (result.next()) recipientId = result.getInt(1); }
        }
        if (recipientId == null) throw new SQLException("Order not found while sending notification.");
        send(connection, orderId, recipientId, "Customer", message);
    }

    @Override
    public void send(Connection connection, int orderId, int recipientUserId, String recipientRole,
                     String message) throws SQLException {
        databaseNotifications.send(connection, orderId, recipientUserId, recipientRole, message);
        if (emailService == null || !emailService.isConfigured()) {
            return;
        }

        String recipient = null;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT email FROM users WHERE user_id = ?")) {
            statement.setInt(1, recipientUserId);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) recipient = result.getString(1);
            }
        }
        if (recipient == null || recipient.trim().isEmpty()) {
            markLatestNotification(connection, orderId, recipientUserId, "Failed");
            return;
        }

        try {
            emailService.sendEmail(recipient, "Food Delivery Order Update", message);
            markLatestNotification(connection, orderId, recipientUserId, "Sent");
        } catch (MessagingException ex) {
            // Keep the order operation and in-app notification available when SMTP is down.
            markLatestNotification(connection, orderId, recipientUserId, "Failed");
        }
    }

    private void markLatestNotification(Connection connection, int orderId, int recipientUserId, String status) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE notifications SET status = ? WHERE notification_id = "
                        + "(SELECT MAX(notification_id) FROM notifications WHERE order_id = ? AND recipient_user_id = ?)")) {
            statement.setString(1, status);
            statement.setInt(2, orderId);
            statement.setInt(3, recipientUserId);
            statement.executeUpdate();
        }
    }
}
