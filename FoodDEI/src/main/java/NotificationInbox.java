import java.awt.Component;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Shared in-app inbox for customer, restaurant manager, and driver observers. */
public final class NotificationInbox {
    private NotificationInbox() { }

    public static void show(Component parent, User user) {
        DefaultTableModel model = new DefaultTableModel(new Object[] { "Order", "Message", "Date" }, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT order_id, message, created_at FROM notifications "
                             + "WHERE recipient_user_id=? ORDER BY notification_id DESC")) {
            statement.setInt(1, user.getUserId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) model.addRow(new Object[] {
                        result.getInt(1), result.getString(2), result.getTimestamp(3) });
            }
            JScrollPane scroll = new JScrollPane(new JTable(model));
            scroll.setPreferredSize(new java.awt.Dimension(750, 300));
            JOptionPane.showMessageDialog(parent, scroll, "My Notifications", JOptionPane.PLAIN_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(parent, ex.getMessage(), "Notifications", JOptionPane.ERROR_MESSAGE);
        }
    }
}
