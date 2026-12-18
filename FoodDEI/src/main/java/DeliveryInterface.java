import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Provides the manager screen for order distance, driver assignment, lifecycle changes, driver profiles and cash recording. Driver profile SQL is executed directly by this screen.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DeliveryInterface extends JFrame {
    /**
     * Manager whose restaurant orders and catalog are managed.
     */
    private final User manager;
    /**
     * Application service used by the screen.
     */
    private final DeliveryService service;
    /**
     * Cash payment service used by the delivery screen.
     */
    private final PaymentService payments;
    /**
     * Order service or order table model used by this screen.
     */
    private final DefaultTableModel orders = tableModel(new String[] {
        "Order ID", "Restaurant", "Customer", "Status", "Type", "Scheduled For", "Driver", "Distance (km)", "Final Bill", "Payment" });
    /**
     * Table model containing displayed driver profiles.
     */
    private final DefaultTableModel drivers = tableModel(new String[] {
        "Driver ID", "Name", "Phone", "Vehicle", "Status", "Distance to restaurant (km)", "Speed (km/h)", "Max distance / range (km)", "Restaurant ID", "Max item units" });
    /**
     * Table displaying managed orders.
     */
    private final JTable orderTable = new JTable(orders);
    /**
     * Table displaying driver profile data.
     */
    private final JTable driverTable = new JTable(drivers);
    /**
     * Toggles the selected delivered order's cash payment.
     */
    private final JToggleButton cashPaid = new JToggleButton("Cash Unpaid");

    /**
     * Creates the DeliveryInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param manager signed in manager performing the operation
     */
    public DeliveryInterface(User manager) {
        this(manager, new DeliveryService(), new PaymentService());
    }

    /**
     * Creates the DeliveryInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param manager signed in manager performing the operation
     * @param service application service used by the screen
     * @param payments cash payment service invoked by the screen
     */
    public DeliveryInterface(User manager, DeliveryService service, PaymentService payments) {
        this.manager = manager;
        this.service = service;
        this.payments = payments;
        setTitle("Delivery Assignment");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane();
        JPanel orderPanel = new JPanel(new BorderLayout());
        orderPanel.add(new JScrollPane(orderTable), BorderLayout.CENTER);
        JPanel actions = new JPanel(new GridLayout(2, 4, 6, 6));
        JComboBox<String> strategy = new JComboBox<String>(new String[] { "Nearest Driver", "Fastest Driver" });
        JComboBox<String> status = new JComboBox<String>(new String[] {
            "Confirmed", "Preparing", "Ready" });
        JButton assign = new JButton("Assign Driver");
        JButton change = new JButton("Update Status");
        JButton distance = new JButton("Set Delivery Distance");
        actions.add(strategy); actions.add(assign); actions.add(status); actions.add(change); actions.add(distance); actions.add(cashPaid);
        orderPanel.add(actions, BorderLayout.SOUTH);
        tabs.addTab("Orders", orderPanel);
        JPanel driverPanel = new JPanel(new BorderLayout());
        driverPanel.add(new JScrollPane(driverTable), BorderLayout.CENTER);
        JPanel driverActions = new JPanel();
        JButton edit = new JButton("Edit Selected Driver");
        driverActions.add(edit);
        driverPanel.add(driverActions, BorderLayout.SOUTH);
        tabs.addTab("Drivers", driverPanel);
        add(tabs, BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        add(refresh, BorderLayout.SOUTH);
        refresh.addActionListener(e -> reload());
        edit.addActionListener(e -> editSelectedDriver());
        assign.addActionListener(e -> {
            try {
                int id = service.assignDriver(manager, selectedOrder(), (String) strategy.getSelectedItem());
                JOptionPane.showMessageDialog(this, "Assigned driver #" + id);
                reload();
            } catch (SQLException | IllegalArgumentException ex) { error(ex); }
        });
        change.addActionListener(e -> {
            try {
                service.changeStatus(manager, selectedOrder(), (String) status.getSelectedItem());
                reload();
            } catch (SQLException | IllegalArgumentException ex) { error(ex); }
        });
        distance.addActionListener(e -> setDistance());
        cashPaid.setEnabled(false);
        orderTable.getSelectionModel().addListSelectionListener(e -> syncCashToggle());
        cashPaid.addActionListener(e -> setCashPayment());
        setSize(1100, 500);
        setLocationRelativeTo(null);
        reload();
    }

    /**
     * Creates a noneditable table model with the supplied column labels.
     *
     * @param columns table column labels
     * @return a table model with noneditable cells
     */
    private static DefaultTableModel tableModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    /**
     * Reads the selected order identifier and rejects an empty selection.
     *
     * @return the selected order identifier
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    private int selectedOrder() {
        int row = orderTable.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select an order first.");
        return ((Number) orders.getValueAt(row, 0)).intValue();
    }

    /**
     * Reloads the screen's order or driver records from the service and database.
     */
    private void reload() {
        try (Connection c = DBConnection.connect()) {
            orders.setRowCount(0);
            try (PreparedStatement s = c.prepareStatement(
                    "SELECT o.order_id, r.name, u.name, o.status, o.order_type, o.scheduled_for, d.name, o.delivery_distance, o.total_amount, p.status "
                    + "FROM orders o JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                    + "JOIN users u ON u.user_id=o.user_id LEFT JOIN drivers d ON d.driver_id=o.driver_id "
                    + "LEFT JOIN payments p ON p.order_id=o.order_id "
                    + "WHERE r.manager_id=? ORDER BY o.order_id DESC")) {
                s.setInt(1, manager.getUserId());
                try (ResultSet r = s.executeQuery()) {
                    while (r.next()) orders.addRow(new Object[] {
                        r.getInt(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getTimestamp(6), r.getString(7), r.getBigDecimal(8), r.getBigDecimal(9),
                        PaymentService.displayStatus(r.getString(10)) });
                }
            }
            drivers.setRowCount(0);
            try (PreparedStatement s = c.prepareStatement(
                    "SELECT d.driver_id, d.name, d.phone, d.driver_type, d.status, d.distance_to_restaurant, "
                    + "d.average_speed, d.max_distance, d.location_restaurant_id FROM drivers d "
                    + "JOIN users u ON u.user_id=d.user_id AND u.role='Driver' ORDER BY d.driver_id");
                 ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    DriverType type = DriverType.named(r.getString(4));
                    drivers.addRow(new Object[] { r.getInt(1), r.getString(2), r.getString(3),
                        type.getName(), r.getString(5), r.getBigDecimal(6), r.getBigDecimal(7),
                        r.getBigDecimal(8), r.getObject(9), type.maximumOrderUnits() });
                }
            }
        } catch (SQLException ex) { error(ex); }
    }

    /**
     * Reflects the selected delivered order's payment state in the toggle.
     */
    private void syncCashToggle() {
        int row = orderTable.getSelectedRow();
        String payment = row < 0 ? null : (String) orderTable.getValueAt(row, 9);
        boolean paid = "Paid".equals(payment);
        cashPaid.setSelected(paid);
        cashPaid.setText(paid ? "Cash Paid" : "Cash Unpaid");
        cashPaid.setEnabled(row >= 0 && "Delivered".equals(orderTable.getValueAt(row, 3))
                && (paid || "Unpaid".equals(payment)));
    }

    /**
     * Applies the requested payment state and refreshes the selected order.
     */
    private void setCashPayment() {
        int id = selectedOrder();
        try {
            payments.setCashPaid(manager, id, cashPaid.isSelected());
        } catch (SQLException | IllegalArgumentException ex) { error(ex); }
        reload();
        for (int row = 0; row < orderTable.getRowCount(); row++) {
            if (Integer.valueOf(id).equals(orderTable.getValueAt(row, 0))) {
                orderTable.setRowSelectionInterval(row, row);
                break;
            }
        }
        syncCashToggle();
    }

    /**
     * Prompts for delivery distance, delegates the update to DeliveryService and reloads the screen.
     */
    private void setDistance() {
        try {
            int id = selectedOrder();
            String input = JOptionPane.showInputDialog(this, "Restaurant to customer distance (km):");
            if (input == null) return;
            BigDecimal distance = number(input, false);
            service.setDistance(manager, id, distance);
            reload();
        } catch (SQLException | IllegalArgumentException ex) { error(ex); }
    }

    /**
     * Edits the delivery details of the selected registered driver.
     */
    private void editSelectedDriver() {
        int row = driverTable.getSelectedRow();
        if (row < 0) { error(new IllegalArgumentException("Select a driver first.")); return; }
        JTextField name = new JTextField(value(row, 1));
        JTextField phone = new JTextField(value(row, 2));
        JComboBox<DriverType> vehicle = new JComboBox<DriverType>(DriverType.options());
        JComboBox<String> state = new JComboBox<String>(new String[] { "Available", "Unavailable" });
        JTextField distance = new JTextField(value(row, 5));
        JTextField speed = new JTextField(value(row, 6));
        JTextField maximum = new JTextField(value(row, 7));
        JLabel maximumLabel = new JLabel();
        JLabel capacity = new JLabel();
        Runnable updateMaximumLabel = () -> updateMaximumLabel(vehicle, maximumLabel, capacity);
        vehicle.addActionListener(e -> updateMaximumLabel.run());
        JComboBox<RestaurantChoice> restaurant;
        try { restaurant = restaurantChoices(row); }
        catch (SQLException ex) { error(ex); return; }
        selectVehicle(row, vehicle);
        state.setSelectedItem(drivers.getValueAt(row, 4));
        updateMaximumLabel.run();
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Name:")); form.add(name);
        form.add(new JLabel("Phone:")); form.add(phone);
        form.add(new JLabel("Vehicle:")); form.add(vehicle);
        form.add(new JLabel("Status:")); form.add(state);
        form.add(new JLabel("Restaurant for this distance:")); form.add(restaurant);
        form.add(new JLabel("Distance to selected restaurant (km):")); form.add(distance);
        form.add(new JLabel("Average speed (km/h):")); form.add(speed);
        form.add(maximumLabel); form.add(maximum);
        form.add(new JLabel("Max order item units:")); form.add(capacity);
        if (JOptionPane.showConfirmDialog(this, form, "Driver Details", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            String driverName = name.getText().trim();
            String driverPhone = phone.getText().trim();
            if (driverName.isEmpty() || driverPhone.isEmpty())
                throw new IllegalArgumentException("Enter a name and phone number.");
            BigDecimal km = number(distance.getText(), false);
            BigDecimal kmh = number(speed.getText(), true);
            BigDecimal max = maximum.getText().trim().isEmpty() ? null : number(maximum.getText(), false);
            RestaurantChoice selected = (RestaurantChoice) restaurant.getSelectedItem();
            if (selected == null) throw new IllegalArgumentException("Add a restaurant first.");
            DriverType selectedType = (DriverType) vehicle.getSelectedItem();
            if (selectedType == null) throw new IllegalArgumentException("Select a driver type.");
            if (selectedType.requiresAvailableRange() && max == null)
                throw new IllegalArgumentException("Enter the electric vehicle's available battery range.");
            String sql = "UPDATE drivers SET name=?, phone=?, driver_type=?, status=?, distance_to_restaurant=?, "
                    + "average_speed=?, max_distance=?, location_restaurant_id=? WHERE driver_id=? AND status <> 'Busy' "
                    + "AND user_id IN (SELECT user_id FROM users WHERE role='Driver')";
            try (Connection c = DBConnection.connect(); PreparedStatement s = c.prepareStatement(sql)) {
                s.setString(1, driverName); s.setString(2, driverPhone);
                s.setString(3, selectedType.getName()); s.setString(4, (String) state.getSelectedItem());
                s.setBigDecimal(5, km); s.setBigDecimal(6, kmh); s.setBigDecimal(7, max);
                s.setInt(8, selected.id);
                s.setInt(9, ((Number) drivers.getValueAt(row, 0)).intValue());
                if (s.executeUpdate() != 1) {
                    throw new IllegalArgumentException("The driver is busy or the account is unavailable. Refresh the list.");
                }
            }
            reload();
        } catch (SQLException | IllegalArgumentException ex) { error(ex); }
    }

    private void updateMaximumLabel(JComboBox<DriverType> vehicle, JLabel maximumLabel, JLabel capacity) {
        DriverType selected = (DriverType) vehicle.getSelectedItem();
        maximumLabel.setText(selected != null && selected.requiresAvailableRange()
                ? "Available battery range (km):"
                : "Max delivery distance (km, blank = no extra limit):");
        capacity.setText(selected == null ? "" : String.valueOf(selected.maximumOrderUnits()));
    }

    private JComboBox<RestaurantChoice> restaurantChoices(int row) throws SQLException {
        JComboBox<RestaurantChoice> restaurant = new JComboBox<RestaurantChoice>();
        try (Connection c = DBConnection.connect(); PreparedStatement s = c.prepareStatement(
                "SELECT restaurant_id, name FROM restaurants WHERE manager_id=? ORDER BY name")) {
            s.setInt(1, manager.getUserId());
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    RestaurantChoice choice = new RestaurantChoice(r.getInt(1), r.getString(2));
                    restaurant.addItem(choice);
                    if (String.valueOf(choice.id).equals(value(row, 8))) restaurant.setSelectedItem(choice);
                }
            }
        }
        return restaurant;
    }

    private void selectVehicle(int row, JComboBox<DriverType> vehicle) {
        for (int i = 0; i < vehicle.getItemCount(); i++) {
            if (vehicle.getItemAt(i).getName().equals(drivers.getValueAt(row, 3))) {
                vehicle.setSelectedIndex(i);
                return;
            }
        }
    }

    /**
     * Reads a driver table cell as text, returning an empty string for null.
     *
     * @param row table row index
     * @param column table column index
     * @return the cell text, or an empty string for null
     */
    private String value(int row, int column) {
        Object value = drivers.getValueAt(row, column);
        return value == null ? "" : value.toString();
    }

    /**
     * Identifies a managed restaurant selected as the reference location for driver distance data.
     *
     * @since 0.0.1-SNAPSHOT
     */
    private static class RestaurantChoice {
        /**
         * Stored id value used by RestaurantChoice.
         */
        final int id;
        /**
         * Stored name value used by RestaurantChoice.
         */
        final String name;
        /**
         * Creates the RestaurantChoice instance using the supplied collaborators and stored values.
         *
         * @param id database identifier represented by this value object
         * @param name display name to store
         */
        RestaurantChoice(int id, String name) { this.id = id; this.name = name; }
        /**
         * Returns the display name used by Swing list and selector controls.
         *
         * @return the display name
         */
        public String toString() { return name; }
    }

    /**
     * Parses a nonnegative decimal no larger than 999999.99 with at most two fractional digits, optionally requiring strict positivity.
     *
     * @param text numeric text to parse
     * @param positive true to require a value greater than zero
     * @return the validated number with scale two
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    private BigDecimal number(String text, boolean positive) {
        try {
            BigDecimal value = new BigDecimal(text.trim());
            if (value.signum() < 0 || (positive && value.signum() == 0) || value.compareTo(new BigDecimal("999999.99")) > 0)
                throw new NumberFormatException();
            return value.setScale(2, java.math.RoundingMode.UNNECESSARY);
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new IllegalArgumentException("Enter valid distances (zero or more) and a speed above zero, with up to two decimal places.");
        }
    }

    /**
     * Displays a delivery management error in a message dialog.
     *
     * @param ex failure whose message is shown
     */
    private void error(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "Delivery", JOptionPane.ERROR_MESSAGE);
    }
}
