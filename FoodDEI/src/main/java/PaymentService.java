import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class PaymentService {
    private final OrderService.ConnectionSource connections;
    public PaymentService() { this(DBConnection::connect); }
    public PaymentService(OrderService.ConnectionSource connections) { this.connections = connections; }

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
