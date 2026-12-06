import jakarta.mail.MessagingException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.logging.Logger;

/**
 * Persists each notification through DatabaseNotificationService and optionally sends email when SMTP credentials are configured. Email is sent before the caller commits its transaction.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class EmailNotificationService implements NotificationService {
    /**
     * Logs delivery failures without exposing account credentials.
     */
    private static final Logger LOGGER = Logger.getLogger(EmailNotificationService.class.getName());
    /**
     * Optional SMTP sender used after storing an in-app notification.
     */
    private final EmailService emailService;
    /**
     * Database writer used to retain each in-app notification.
     */
    private final DatabaseNotificationService databaseNotifications = new DatabaseNotificationService();

    /**
     * Creates the EmailNotificationService instance with its default application configuration.
     */
    public EmailNotificationService() {
        this(new EmailService());
    }

    /**
     * Creates the EmailNotificationService instance using the supplied collaborators and stored values.
     *
     * @param emailService email sender used when SMTP is configured
     */
    public EmailNotificationService(EmailService emailService) {
        this.emailService = emailService;
    }

    /**
     * Stores or delivers an order notification using the supplied JDBC connection and the selected notification implementation.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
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
            LOGGER.warning("SMTP failed for order #" + orderId + " (" + ex.getClass().getSimpleName() + ").");
            markLatestNotification(connection, orderId, recipientUserId, "Failed");
        }
    }

    /**
     * Updates the most recent notification status for this order and recipient.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param recipientUserId database user identifier of the notification recipient
     * @param status status value to record
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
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
