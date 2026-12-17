import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Displays assigned orders, lets the driver record pickup and handoff, and provides access to notifications.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DriverDashboard extends JFrame {
    /**
     * Signed in driver whose linked profile identifies assigned orders.
     */
    private final User driver;
    /**
     * Sign in screen restored when the user signs out.
     */
    private final SignInterface signIn;
    /**
     * Read only table model for the records displayed by this screen.
     */
    private final DefaultTableModel model = new DefaultTableModel(
            new Object[] { "Order ID", "Restaurant", "Status", "Customer", "Delivery Address", "Distance (km)", "Total" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    /**
     * Table of deliveries assigned to the current driver.
     */
    private final JTable deliveryTable = new JTable(model);
    /**
     * Service that validates and records driver status changes.
     */
    private final DeliveryService service;
    /**
     * Shows the next available action for the selected delivery.
     */
    private final JButton deliveryAction = new JButton();

    /**
     * Creates the DriverDashboard instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param driver signed in driver whose deliveries are displayed
     * @param signIn sign in screen to restore when navigating back
     */
    public DriverDashboard(User driver, SignInterface signIn) {
        this(driver, signIn, new DeliveryService());
    }

    /**
     * Loads the signed-in driver's deliveries and uses the supplied service for status changes.
     *
     * @param driver signed-in driver
     * @param signIn sign-in screen restored on sign-out
     * @param service service responsible for delivery status changes
     */
    DriverDashboard(User driver, SignInterface signIn, DeliveryService service) {
        if (driver == null || !"Driver".equals(driver.getRole())) {
            throw new IllegalArgumentException("Sign in with a driver account to open this page.");
        }
        this.driver = driver;
        this.signIn = signIn;
        this.service = service;
        setTitle("Driver Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        add(new JLabel("Deliveries assigned to you"), BorderLayout.NORTH);
        deliveryTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(deliveryTable), BorderLayout.CENTER);

        JButton refresh = new JButton("Refresh Deliveries");
        JButton notifications = new JButton("My Notifications");
        JButton signOut = new JButton("Sign Out");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(deliveryAction);
        actions.add(refresh);
        actions.add(notifications);
        actions.add(signOut);
        add(actions, BorderLayout.SOUTH);
        refresh.addActionListener(event -> {
            loadDeliveries();
        });
        deliveryTable.getSelectionModel().addListSelectionListener(event -> updateDeliveryAction());
        deliveryAction.addActionListener(event -> advanceDelivery());
        notifications.addActionListener(event -> NotificationInbox.show(this, driver));
        signOut.addActionListener(event -> signOut());

        setSize(850, 420);
        setLocationRelativeTo(null);
        loadDeliveries();
    }

    /**
     * Loads deliveries assigned to a drivers row linked to the signed in user.
     */
    private void loadDeliveries() {
        model.setRowCount(0);
        String sql = "SELECT o.order_id, r.name, o.status, c.name, o.delivery_address, "
                + "o.delivery_distance, o.total_amount "
                + "FROM drivers d JOIN orders o ON o.driver_id=d.driver_id "
                + "JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                + "JOIN users c ON c.user_id=o.user_id "
                + "WHERE d.user_id=? ORDER BY o.created_at DESC, o.order_id DESC";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, driver.getUserId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    model.addRow(new Object[] { result.getInt(1), result.getString(2), result.getString(3),
                            result.getString(4), result.getString(5), result.getBigDecimal(6), result.getBigDecimal(7) });
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Driver Deliveries", JOptionPane.ERROR_MESSAGE);
        }
        updateDeliveryAction();
    }

    /**
     * Shows the action available for the selected order's current status.
     */
    private void updateDeliveryAction() {
        String NextStatus = selectedDeliveryStatus();
        deliveryAction.setVisible(NextStatus != null);
        if (NextStatus != null) {
            deliveryAction.setText("Delivered".equals(NextStatus) ? "Mark Delivered" : "Start Delivery");
        }
    }

    /**
     * Reads the next status for the selected delivery.
     *
     * @return the next status, or null when the selection has no available action
     */
    private String selectedDeliveryStatus() {
        int row = deliveryTable.getSelectedRow();
        return row < 0 ? null : DeliveryService.nextDeliveryStatus((String) deliveryTable.getValueAt(row, 2));
    }

    /**
     * Advances the selected delivery and refreshes its status.
     */
    private void advanceDelivery() {
        String next = selectedDeliveryStatus();
        if (next == null) return;
        int orderId = (Integer) deliveryTable.getValueAt(deliveryTable.getSelectedRow(), 0);
        try {
            service.changeDriverStatus(driver, orderId, next);
        } catch (SQLException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Driver Deliveries", JOptionPane.ERROR_MESSAGE);
        }
        loadDeliveries();
        for (int row = 0; row < deliveryTable.getRowCount(); row++) {
            if (Integer.valueOf(orderId).equals(deliveryTable.getValueAt(row, 0))) {
                deliveryTable.setRowSelectionInterval(row, row);
                break;
            }
        }
    }

    /**
     * Closes this screen and restores sign in.
     */
    private void signOut() {
        dispose();
        signIn.setLocationRelativeTo(null);
        signIn.setVisible(true);
    }
}
