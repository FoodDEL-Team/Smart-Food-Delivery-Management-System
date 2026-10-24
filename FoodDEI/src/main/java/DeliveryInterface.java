import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public class DeliveryInterface extends JFrame {
    private final User manager;
    private final DeliveryService service = new DeliveryService();
    private final PaymentService payments = new PaymentService();
    private final DefaultTableModel orders = tableModel(new String[] {
        "Order ID", "Restaurant", "Customer", "Status", "Type", "Scheduled For", "Driver", "Distance (km)", "Final Bill", "Payment" });
    private final DefaultTableModel drivers = tableModel(new String[] {
        "Driver ID", "Name", "Phone", "Vehicle", "Status", "Distance to restaurant (km)", "Speed (km/h)", "Max distance / range (km)", "Restaurant ID", "Max item units" });
    private final JTable orderTable = new JTable(orders);
    private final JTable driverTable = new JTable(drivers);

    public DeliveryInterface(User manager) {
        this.manager = manager;
        setTitle("Delivery Assignment");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane();
        JPanel orderPanel = new JPanel(new BorderLayout());
        orderPanel.add(new JScrollPane(orderTable), BorderLayout.CENTER);
        JPanel actions = new JPanel();
        JComboBox<String> strategy = new JComboBox<String>(new String[] { "Nearest Driver", "Fastest Driver" });
        JComboBox<String> status = new JComboBox<String>(new String[] {
            "Confirmed", "Preparing", "Ready", "Out for Delivery", "Delivered" });
        JButton assign = new JButton("Assign Driver");
        JButton change = new JButton("Update Status");
        JButton distance = new JButton("Set Delivery Distance");
        JButton payment = new JButton("Record Cash Payment");
        actions.add(strategy); actions.add(assign); actions.add(status); actions.add(change); actions.add(distance); actions.add(payment);
        orderPanel.add(actions, BorderLayout.SOUTH);
        tabs.addTab("Orders", orderPanel);
        JPanel driverPanel = new JPanel(new BorderLayout());
        driverPanel.add(new JScrollPane(driverTable), BorderLayout.CENTER);
        JPanel driverActions = new JPanel();
        JButton add = new JButton("Add Driver");
        JButton edit = new JButton("Edit Selected Driver");
        driverActions.add(add); driverActions.add(edit);
        driverPanel.add(driverActions, BorderLayout.SOUTH);
        tabs.addTab("Drivers", driverPanel);
        add(tabs, BorderLayout.CENTER);
        JButton refresh = new JButton("Refresh");
        add(refresh, BorderLayout.SOUTH);
        refresh.addActionListener(e -> reload());
        add.addActionListener(e -> driverForm(false));
        edit.addActionListener(e -> driverForm(true));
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
        payment.addActionListener(e -> recordCashPayment());
        setSize(1100, 500);
        setLocationRelativeTo(null);
        reload();
    }

    private static DefaultTableModel tableModel(String[] columns) {
        return new DefaultTableModel(columns, 0) {
            public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private int selectedOrder() {
        int row = orderTable.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select an order first.");
        return ((Number) orders.getValueAt(row, 0)).intValue();
    }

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
                        r.getInt(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getTimestamp(6), r.getString(7), r.getBigDecimal(8), r.getBigDecimal(9), r.getString(10) });
                }
            }
            drivers.setRowCount(0);
            try (PreparedStatement s = c.prepareStatement(
                    "SELECT driver_id, name, phone, driver_type, status, distance_to_restaurant, average_speed, max_distance, location_restaurant_id FROM drivers ORDER BY driver_id");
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

    private void recordCashPayment() {
        try {
            int id = selectedOrder();
            String input = JOptionPane.showInputDialog(this, "Cash received for order #" + id + ":");
            if (input == null) return;
            BigDecimal amount = new BigDecimal(input.trim()).setScale(2, java.math.RoundingMode.UNNECESSARY);
            payments.processCash(manager, id, amount);
            reload();
        } catch (SQLException | IllegalArgumentException | ArithmeticException ex) { error(ex); }
    }

    private void setDistance() {
        try {
            int id = selectedOrder();
            String input = JOptionPane.showInputDialog(this, "Restaurant to customer distance (km):");
            if (input == null) return;
            BigDecimal distance = number(input, false);
            try (Connection c = DBConnection.connect()) {
                c.setAutoCommit(false);
                try {
                    BigDecimal subtotal;
                    String pricingName;
                    String orderTypeName;
                    try (PreparedStatement s = c.prepareStatement(
                            "SELECT o.food_subtotal, o.pricing_strategy, o.order_type FROM orders o JOIN restaurants r ON r.restaurant_id=o.restaurant_id "
                            + "WHERE o.order_id=? AND r.manager_id=? AND o.driver_id IS NULL AND o.status IN ('Pending','Confirmed','Preparing','Ready') FOR UPDATE OF o")) {
                        s.setInt(1, id); s.setInt(2, manager.getUserId());
                        try (ResultSet r = s.executeQuery()) {
                            if (!r.next()) throw new IllegalArgumentException("Set the distance before assigning a driver.");
                            subtotal = r.getBigDecimal(1); pricingName = r.getString(2); orderTypeName = r.getString(3);
                        }
                    }
                    PricingStrategy pricing = PricingStrategy.named(pricingName);
                    OrderType orderType = OrderType.named(orderTypeName);
                    BigDecimal fee = PricingStrategy.deliveryCharge(pricingName, distance)
                            .add(orderType.additionalDeliveryFee()).setScale(2, java.math.RoundingMode.HALF_UP);
                    BigDecimal total = pricing.calculate(subtotal, distance, orderType.additionalDeliveryFee());
                    BigDecimal discount = PricingStrategy.discount(pricingName, subtotal, fee);
                    try (PreparedStatement s = c.prepareStatement(
                            "UPDATE orders SET delivery_distance=?, delivery_fee=?, discount_amount=?, total_amount=? WHERE order_id=?")) {
                        s.setBigDecimal(1, distance); s.setBigDecimal(2, fee); s.setBigDecimal(3, discount);
                        s.setBigDecimal(4, total); s.setInt(5, id); s.executeUpdate();
                    }
                    try (PreparedStatement s = c.prepareStatement("UPDATE payments SET amount=? WHERE order_id=? AND status='Pending'")) {
                        s.setBigDecimal(1, total); s.setInt(2, id); s.executeUpdate();
                    }
                    c.commit();
                } catch (SQLException | RuntimeException ex) {
                    c.rollback(); throw ex;
                }
            }
            reload();
        } catch (SQLException | IllegalArgumentException ex) { error(ex); }
    }

    private void driverForm(boolean editing) {
        int row = driverTable.getSelectedRow();
        if (editing && row < 0) { error(new IllegalArgumentException("Select a driver first.")); return; }
        JTextField name = new JTextField(editing ? String.valueOf(drivers.getValueAt(row, 1)) : "");
        JTextField phone = new JTextField(editing ? String.valueOf(drivers.getValueAt(row, 2)) : "");
        JComboBox<DriverType> vehicle = new JComboBox<DriverType>(DriverType.options());
        JComboBox<String> state = new JComboBox<String>(new String[] { "Available", "Unavailable" });
        JTextField distance = new JTextField(editing ? value(row, 5) : "");
        JTextField speed = new JTextField(editing ? value(row, 6) : "");
        JTextField maximum = new JTextField(editing ? value(row, 7) : "");
        JLabel maximumLabel = new JLabel();
        JLabel capacity = new JLabel();
        Runnable updateMaximumLabel = () -> {
            DriverType selected = (DriverType) vehicle.getSelectedItem();
            maximumLabel.setText(selected != null && selected.requiresAvailableRange()
                    ? "Available battery range (km):"
                    : "Max delivery distance (km, blank = no extra limit):");
            capacity.setText(selected == null ? "" : String.valueOf(selected.maximumOrderUnits()));
        };
        vehicle.addActionListener(e -> updateMaximumLabel.run());
        JComboBox<RestaurantChoice> restaurant = new JComboBox<RestaurantChoice>();
        try (Connection c = DBConnection.connect(); PreparedStatement s = c.prepareStatement(
                "SELECT restaurant_id, name FROM restaurants WHERE manager_id=? ORDER BY name")) {
            s.setInt(1, manager.getUserId());
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    RestaurantChoice choice = new RestaurantChoice(r.getInt(1), r.getString(2));
                    restaurant.addItem(choice);
                    if (editing && String.valueOf(choice.id).equals(value(row, 8))) restaurant.setSelectedItem(choice);
                }
            }
        } catch (SQLException ex) { error(ex); return; }
        if (editing) {
            vehicle.setSelectedItem(DriverType.named(String.valueOf(drivers.getValueAt(row, 3))));
            state.setSelectedItem(drivers.getValueAt(row, 4));
        }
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
            if (name.getText().trim().isEmpty() || phone.getText().trim().isEmpty())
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
            String sql = editing
                ? "UPDATE drivers SET name=?, phone=?, driver_type=?, status=?, distance_to_restaurant=?, average_speed=?, max_distance=?, location_restaurant_id=? WHERE driver_id=? AND status <> 'Busy'"
                : "INSERT INTO drivers (name, phone, driver_type, status, distance_to_restaurant, average_speed, max_distance, location_restaurant_id) VALUES (?,?,?,?,?,?,?,?)";
            try (Connection c = DBConnection.connect(); PreparedStatement s = c.prepareStatement(sql)) {
                s.setString(1, name.getText().trim()); s.setString(2, phone.getText().trim());
                s.setString(3, selectedType.getName()); s.setString(4, (String) state.getSelectedItem());
                s.setBigDecimal(5, km); s.setBigDecimal(6, kmh); s.setBigDecimal(7, max);
                s.setInt(8, selected.id);
                if (editing) s.setInt(9, ((Number) drivers.getValueAt(row, 0)).intValue());
                if (s.executeUpdate() != 1) throw new IllegalArgumentException("A busy driver's details cannot be edited.");
            }
            reload();
        } catch (SQLException | IllegalArgumentException ex) { error(ex); }
    }

    private String value(int row, int column) {
        Object value = drivers.getValueAt(row, column);
        return value == null ? "" : value.toString();
    }

    private static class RestaurantChoice {
        final int id;
        final String name;
        RestaurantChoice(int id, String name) { this.id = id; this.name = name; }
        public String toString() { return name; }
    }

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

    private void error(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "Delivery", JOptionPane.ERROR_MESSAGE);
    }
}
