import java.sql.Connection;
import java.sql.SQLException;

public interface NotificationService {
    void send(Connection connection, int orderId, String message) throws SQLException;
}
