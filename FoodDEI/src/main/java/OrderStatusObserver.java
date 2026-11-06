import java.sql.Connection;
import java.sql.SQLException;

/** Receives order changes for one notification audience. */
public interface OrderStatusObserver {
    Integer recipient(Integer customerId, Integer restaurantManagerId, Integer driverUserId);
    void update(Connection connection, int orderId, int recipientId, String message) throws SQLException;
}
