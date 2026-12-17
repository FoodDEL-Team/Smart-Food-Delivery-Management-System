import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Updates cash payments for delivered orders owned by the signed-in manager.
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
        if (received == null || received.signum() <= 0)
            throw new IllegalArgumentException("Enter a valid cash amount.");
        updateCashPayment(manager, orderId, true, received);
    }

    /**
     * Sets the selected cash payment to Paid or returns it to its unpaid state.
     *
     * @param manager manager who owns the delivered order
     * @param orderId order database identifier
     * @param paid whether cash has been received
     * @throws SQLException if the payment cannot be updated
     */
    public void setCashPaid(User manager, int orderId, boolean paid) throws SQLException {
        updateCashPayment(manager, orderId, paid, null);
    }

    /**
     * Locks the delivered order, verifies ownership and saves the requested payment state.
     *
     * @param manager manager who owns the order
     * @param orderId order database identifier
     * @param paid whether the payment should be recorded as paid
     * @param received exact cash amount for amount-based recording, or null for a toggle
     * @throws SQLException if the payment cannot be updated
     */
    private void updateCashPayment(User manager, int orderId, boolean paid, BigDecimal received) throws SQLException {
        if (manager == null || !"Manager".equals(manager.getRole()))
            throw new IllegalArgumentException("Sign in as a manager to update cash payments.");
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
                if (received != null) {
                    if (received.compareTo(total) != 0) {
                        throw new IllegalArgumentException("Cash received must match the final bill of " + total.toPlainString() + ".");
                    }
                }
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE payments SET amount=?, status=?, "
                        + "paid_at=CASE WHEN ? THEN COALESCE(paid_at, CURRENT_TIMESTAMP) ELSE NULL END "
                        + "WHERE order_id=? AND method='Cash' AND (status='Pending' OR (? AND status='Paid'))")) {
                    s.setBigDecimal(1, total);
                    s.setString(2, paid ? "Paid" : "Pending");
                    s.setBoolean(3, paid);
                    s.setInt(4, orderId);
                    s.setBoolean(5, received == null);
                    if (s.executeUpdate() != 1)
                        throw new IllegalArgumentException("This cash payment is already recorded or unavailable.");
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback(); throw ex;
            }
        }
    }

    /**
     * Displays the stored Pending status as Unpaid.
     *
     * @param status stored payment status
     * @return payment status shown in the order table
     */
    static String displayStatus(String status) {
        // String normalizedStatus = status.trim();
        // return normalizedStatus;
        return "Pending".equals(status) ? "Unpaid" : status;
    }
}
