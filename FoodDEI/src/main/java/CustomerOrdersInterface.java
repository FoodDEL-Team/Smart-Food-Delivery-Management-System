import java.awt.BorderLayout;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.sql.SQLException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

/**
 * Displays the signed in customer's order summaries, supports cancellation of Pending orders, and shows stored recipient notifications.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class CustomerOrdersInterface extends JFrame {
    /**
     * Customer whose orders or cart are managed.
     */
    private final User customer;
    /**
     * Application service used by the screen.
     */
    private final OrderService service;
    /**
     * Read only table model for the records displayed by this screen.
     */
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] { "Order ID", "Restaurant", "Status", "Type", "Scheduled For", "Delivery Address", "Pricing", "Delivery Fee", "Discount", "Final Bill", "Payment" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    /**
     * Creates the CustomerOrdersInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param customer signed in customer performing the operation
     * @param service application service used by the screen
     */
    public CustomerOrdersInterface(User customer, OrderService service) {
        this.customer = customer; this.service = service;
        setTitle("My Orders");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(6, 6));
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(table), BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        JButton cancel = new JButton("Cancel Pending Order");
        cancel.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            int SelectedRow = table.getSelectedRow();
            cancel.setEnabled(SelectedRow >= 0 && "Pending".equals(model.getValueAt(SelectedRow, 2)));
        });
        JPanel actions = new JPanel(); actions.add(refresh); actions.add(cancel);
        JButton notifications = new JButton("My Notifications");
        actions.add(notifications);
        notifications.addActionListener(event -> {
            showNotifications();
        });
        add(actions, BorderLayout.SOUTH);
        refresh.addActionListener(event -> {
            reload();
        });
        cancel.addActionListener(event -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int id = ((Number) model.getValueAt(row, 0)).intValue();
            if (JOptionPane.showConfirmDialog(this, "Cancel order #" + id + "?", "Cancel Order",
                    JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            try { service.cancelOrder(customer, id); }
            catch (SQLException | IllegalArgumentException ex) { showError(ex); }
            reload();
        });
        setSize(1050, 400); setLocationRelativeTo(null); reload();
    }
    /**
     * Reloads the screen's order or driver records from the service and database.
     */
    private void reload() {
        try {
            java.util.List<OrderService.OrderSummary> orders = service.listOrders(customer);
            model.setRowCount(0);
            for (OrderService.OrderSummary order : orders)
                model.addRow(new Object[] { order.id, order.restaurant, order.status, order.orderType, order.scheduledFor,
                        order.address,
                        order.pricingStrategy, order.deliveryFee, order.discount, order.total,
                        PaymentService.displayStatus(order.paymentStatus) });
        } catch (SQLException ex) { showError(ex); }
    }
    /**
     * Displays a validation or database error in the screen's message dialog.
     *
     * @param ex failure whose message is shown
     */
    private void showError(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "Orders", JOptionPane.ERROR_MESSAGE);
    }
    /**
     * Loads notifications for the signed in customer and displays them in a dialog.
     */
    private void showNotifications() {
        DefaultTableModel messages = new DefaultTableModel(new Object[] { "Order", "Message", "Date" }, 0) {
            public boolean isCellEditable(int row, int column) { return false; }
        };
        try (Connection c = DBConnection.connect(); PreparedStatement s = c.prepareStatement(
                "SELECT n.order_id, n.message, n.created_at FROM notifications n "
                + "WHERE n.recipient_user_id=? ORDER BY n.notification_id DESC")) {
            s.setInt(1, customer.getUserId());
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) messages.addRow(new Object[] { r.getInt(1), r.getString(2), r.getTimestamp(3) });
            }
            JScrollPane scroll = new JScrollPane(new JTable(messages));
            scroll.setPreferredSize(new java.awt.Dimension(750, 300));
            JOptionPane.showMessageDialog(this, scroll, "My Notifications", JOptionPane.PLAIN_MESSAGE);
        } catch (SQLException ex) { showError(ex); }
    }
}
