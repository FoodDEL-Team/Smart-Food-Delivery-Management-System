import java.sql.Connection;
import java.sql.SQLException;

/** Receives order changes for one notification audience. */
/**
 * Resolves one audience's user identifier and receives an order notification inside the active transaction. A null recipient means that audience is skipped.
 *
 * @since 0.0.1-SNAPSHOT
 */
public interface OrderStatusObserver {
    /**
     * Selects this observer's audience user identifier from the supplied order participants.
     *
     * @param customerId ordering customer user identifier
     * @param restaurantManagerId restaurant manager user identifier
     * @param driverUserId assigned driver user identifier, or null when unlinked
     * @return the audience user identifier, or null when no recipient is available
     */
    Integer recipient(Integer customerId, Integer restaurantManagerId, Integer driverUserId);
    /**
     * Delegates the order update to NotificationService for this observer's recipient and role.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param orderId order database identifier
     * @param recipientId resolved recipient user identifier
     * @param message notification or validation message to display or store
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    void update(Connection connection, int orderId, int recipientId, String message) throws SQLException;
}
