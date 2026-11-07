import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Records cash for a manager's Delivered order when the positive received amount exactly matches the final bill and its cash payment is Pending. Successful recording sets Paid but does not populate paid_at.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class PaymentService {
    /**
     * JDBC connection provider injected into this service.
     */
    private final OrderService.ConnectionSource connections;
    /**
     * Creates the PaymentService instance with its default application configuration.
     */
    public PaymentService() { this(DBConnection::connect); }
    /**
     * Creates the PaymentService instance using the supplied collaborators and stored values.
     *
     * @param connections connection source used for JDBC access
     */
    public PaymentService(OrderService.ConnectionSource connections) { this.connections = connections; }

    /**
     * Marks the Pending Cash payment of the manager's Delivered order Paid when the positive received amount equals the final bill.
     *
     * @param manager signed in manager performing the operation
     * @param orderId order database identifier
     * @param received cash amount received, which must exactly match the final bill
     * @throws SQLException if a JDBC query, update or connection operation fails
     * @throws IllegalArgumentException if role, ownership, input or workflow checks reject the operation
     */
    public void processCash(User manager, int orderId, BigDecimal received) throws SQLException {
        if (manager == null || !"Manager".equals(manager.getRole()))
            throw new IllegalArgumentException("Sign in as a manager to record cash payments.");
        if (received == null || received.signum() <= 0)
            throw new IllegalArgumentException("Enter a valid cash amount.");
        try (Connection c = connections.open()) {
            c.setAutoCommit(false);
            try {
                BigDecimal total;
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT o.total_amount FROM orders o JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                        + "WHERE o.order_id=? AND r.manager_id=? AND o.status='Delivered' FOR UPDATE OF o")) {
                    s.setInt(1, orderId); s.setInt(2, manager.getUserId());
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new IllegalArgumentException("Cash can be recorded only for your delivered orders.");
                        total = r.getBigDecimal(1);
                    }
                }
                if (received.compareTo(total) != 0)
                    throw new IllegalArgumentException("Cash received must match the final bill of " + total.toPlainString() + ".");
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE payments SET amount=?, status='Paid' WHERE order_id=? AND method='Cash' AND status='Pending'")) {
                    s.setBigDecimal(1, received); s.setInt(2, orderId);
                    if (s.executeUpdate() != 1) throw new IllegalArgumentException("This cash payment is already recorded or unavailable.");
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback(); throw ex;
            }
        }
    }
}
