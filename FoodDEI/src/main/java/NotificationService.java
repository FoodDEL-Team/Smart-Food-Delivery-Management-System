import java.sql.Connection;
import java.sql.SQLException;

/**
 * Defines notification delivery using an existing JDBC transaction. The recipient specific default method delegates to the simpler order notification contract unless overridden.
 *
 * @since 0.0.1-SNAPSHOT
 */
public interface NotificationService {
    /**
     * Stores or delivers an order notification using the supplied JDBC connection and the selected notification implementation.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    void send(Connection connection, int orderId, String message) throws SQLException;

    /** Send an order notification to a specific application's signed-in user. */
    /**
     * Stores or delivers an order notification using the supplied JDBC connection and the selected notification implementation.
     *
     * <p>The default implementation delegates to the order-only send method.
     * Implementations override this method for recipient specific storage.</p>
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param recipientUserId database user identifier of the notification recipient
     * @param recipientRole notification audience role
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    default void send(Connection connection, int orderId, int recipientUserId, String recipientRole,
                      String message) throws SQLException {
        send(connection, orderId, message);
    }
}
