import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;


/**
 * Manages the signed in manager's restaurant catalog, menu availability and deletion requests, and opens delivery management and notification screens.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class ManagerDashboard extends JFrame {
    /**
     * Manager whose restaurant orders and catalog are managed.
     */
    private final User manager;
    /**
     * Sign in screen restored when the user signs out.
     */
    private final SignInterface signIn;
    /**
     * Selector containing the manager's restaurants.
     */
    private final JComboBox<Restaurant> restaurants = new JComboBox<Restaurant>();
    /**
     * Read only menu table model.
     */
    private final DefaultTableModel menuModel = new DefaultTableModel(
            new Object[] { "Item ID", "Item", "Price", "Available" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    /**
     * Table displaying the selected restaurant's menu.
     */
    private final JTable menuTable = new JTable(menuModel);

    /**
     * Creates the ManagerDashboard instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param manager signed in manager performing the operation
     * @param signIn sign in screen to restore when navigating back
     */
    public ManagerDashboard(User manager, SignInterface signIn) {
        this.manager = manager;
        this.signIn = signIn;
        setTitle("Manager Dashboard");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        JPanel top = new JPanel(new BorderLayout(8, 0));
        top.add(new JLabel("Your restaurants:"), BorderLayout.WEST);
        top.add(restaurants, BorderLayout.CENTER);
        JButton addRestaurant = new JButton("Add Restaurant");
        top.add(addRestaurant, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(menuTable), BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(2, 3, 6, 6));
        JButton addItem = new JButton("Add Menu Item");
        JButton toggleItem = new JButton("Mark Available / Unavailable");
        JButton removeItem = new JButton("Remove Menu Item");
        JButton removeRestaurant = new JButton("Remove Restaurant");
        JButton signOut = new JButton("Sign Out");
        JButton notifications = new JButton("My Notifications");
        JButton deliveries = new JButton("Orders and Deliveries");
        actions.add(addItem);
        actions.add(toggleItem);
        actions.add(removeItem);
        actions.add(removeRestaurant);
        actions.add(signOut);
        actions.add(notifications);
        actions.add(deliveries);
        add(actions, BorderLayout.SOUTH);

        restaurants.addActionListener(event -> loadMenu());
        addRestaurant.addActionListener(event -> addRestaurant());
        addItem.addActionListener(event -> addMenuItem());
        toggleItem.addActionListener(event -> toggleAvailability());
        removeItem.addActionListener(event -> removeMenuItem());
        removeRestaurant.addActionListener(event -> removeRestaurant());
        signOut.addActionListener(event -> signOut());
        notifications.addActionListener(event -> NotificationInbox.show(this, manager));
        deliveries.addActionListener(event -> new DeliveryInterface(manager).setVisible(true));

        setSize(620, 420);
        setLocationRelativeTo(null);
        boolean loaded = loadRestaurants();
        if (loaded && restaurants.getItemCount() == 0) {
            javax.swing.SwingUtilities.invokeLater(this::promptForFirstRestaurant);
        }
    }

    /**
     * Asks a manager with an empty catalog whether to set up a first restaurant.
     */
    private void promptForFirstRestaurant() {
        int answer = JOptionPane.showConfirmDialog(this,
                "You have not set up a restaurant yet. Set one up now?",
                "Restaurant Setup", JOptionPane.YES_NO_OPTION);
        if (answer == JOptionPane.YES_OPTION) addRestaurant();
    }

    /**
     * Loads the screen's restaurant choices from PostgreSQL.
     *
     * @return true when the manager restaurant list loads successfully
     */
    private boolean loadRestaurants() {
        restaurants.removeAllItems();
        String sql = "SELECT restaurant_id, name FROM restaurants WHERE manager_id = ? ORDER BY name";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, manager.getUserId());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) restaurants.addItem(
                        new Restaurant(result.getInt("restaurant_id"), result.getString("name")));
            }
        } catch (SQLException ex) {
            String message = "Could not load your restaurants: " + ex.getMessage();
            if ("42703".equals(ex.getSQLState())) {
                message = "The database is missing restaurant ownership. Set up a new database "
                        + "using the complete food del schema.sql, then sign in again.";
            }
            showError(message);
            return false;
        }
        loadMenu();
        return true;
    }

    /**
     * Loads menu rows for the selected restaurant; the customer catalog includes only available items.
     */
    private void loadMenu() {
        menuModel.setRowCount(0);
        Restaurant restaurant = (Restaurant) restaurants.getSelectedItem();
        if (restaurant == null) return;
        String sql = "SELECT item_id, name, price, is_available FROM menu_items WHERE restaurant_id = ? ORDER BY name";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, restaurant.id);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) menuModel.addRow(new Object[] {
                        result.getInt("item_id"), result.getString("name"), result.getBigDecimal("price"),
                        result.getBoolean("is_available") ? "Available" : "Unavailable" });
            }
        } catch (SQLException ex) {
            showError("Could not load menu items: " + ex.getMessage());
        }
    }

    /**
     * Collects restaurant details and inserts a restaurant owned by the current manager.
     */
    private void addRestaurant() {
        JTextField name = new JTextField(20);
        JTextField address = new JTextField(20);
        JTextField zone = new JTextField(20);
        JTextField minimum = new JTextField("0.00", 20);
        JCheckBox open = new JCheckBox("Restaurant is open", true);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Restaurant name:")); form.add(name);
        form.add(new JLabel("Address:")); form.add(address);
        form.add(new JLabel("Delivery zone:")); form.add(zone);
        form.add(new JLabel("Minimum order:")); form.add(minimum);
        form.add(new JLabel("Status:")); form.add(open);
        while (true) {
            int answer = JOptionPane.showConfirmDialog(this, form, "Set Up Restaurant",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) return;
            try {
                String restaurantName = name.getText().trim();
                String restaurantAddress = address.getText().trim();
                String deliveryZone = zone.getText().trim();
                BigDecimal minimumOrder = new BigDecimal(minimum.getText().trim());
                if (restaurantName.isEmpty() || restaurantAddress.isEmpty() || deliveryZone.isEmpty()
                        || minimumOrder.signum() < 0) {
                    throw new IllegalArgumentException("Fill in all fields and use a non-negative minimum order.");
                }
                String sql = "INSERT INTO restaurants (manager_id, name, address, delivery_zone, minimum_order, is_open) VALUES (?, ?, ?, ?, ?, ?)";
                try (Connection connection = DBConnection.connect();
                     PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setInt(1, manager.getUserId());
                    statement.setString(2, restaurantName);
                    statement.setString(3, restaurantAddress);
                    statement.setString(4, deliveryZone);
                    statement.setBigDecimal(5, minimumOrder);
                    statement.setBoolean(6, open.isSelected());
                    statement.executeUpdate();
                }
                loadRestaurants();
                return;
            } catch (IllegalArgumentException ex) {
                showError(ex.getMessage() == null ? "Enter a valid minimum order." : ex.getMessage());
            } catch (SQLException ex) {
                showError("Could not save the restaurant: " + ex.getMessage());
                return;
            }
        }
    }

    /**
     * Collects a name, decimal price and availability flag and inserts an item for the selected restaurant.
     */
    private void addMenuItem() {
        Restaurant restaurant = (Restaurant) restaurants.getSelectedItem();
        if (restaurant == null) {
            showError("Set up a restaurant before adding menu items.");
            return;
        }
        JTextField name = new JTextField(20);
        JTextField price = new JTextField(20);
        JCheckBox available = new JCheckBox("Item is available", true);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Item name:")); form.add(name);
        form.add(new JLabel("Price:")); form.add(price);
        form.add(new JLabel("Status:")); form.add(available);
        while (true) {
            int answer = JOptionPane.showConfirmDialog(this, form, "Add Menu Item",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (answer != JOptionPane.OK_OPTION) return;
            try {
                String itemName = name.getText().trim();
                BigDecimal itemPrice = new BigDecimal(price.getText().trim());
                if (itemName.isEmpty() || itemPrice.signum() < 0)
                    throw new IllegalArgumentException("Enter an item name and a non-negative price.");
                String sql = "INSERT INTO menu_items (restaurant_id, name, price, is_available) VALUES (?, ?, ?, ?)";
                try (Connection connection = DBConnection.connect();
                     PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setInt(1, restaurant.id);
                    statement.setString(2, itemName);
                    statement.setBigDecimal(3, itemPrice);
                    statement.setBoolean(4, available.isSelected());
                    statement.executeUpdate();
                }
                loadMenu();
                return;
            } catch (IllegalArgumentException ex) {
                showError(ex.getMessage() == null ? "Enter a valid price." : ex.getMessage());
            } catch (SQLException ex) {
                showError("Could not save the menu item: " + ex.getMessage());
                return;
            }
        }
    }

    /**
     * Toggles availability for the selected restaurant menu item.
     */
    private void toggleAvailability() {
        Restaurant restaurant = (Restaurant) restaurants.getSelectedItem();
        int row = menuTable.getSelectedRow();
        if (restaurant == null || row < 0) {
            showError("Select a menu item first.");
            return;
        }
        int SelectedItem = ((Number) menuModel.getValueAt(row, 0)).intValue();
        boolean currentlyAvailable = "Available".equals(menuModel.getValueAt(row, 3));
        String sql = "UPDATE menu_items SET is_available = ? WHERE restaurant_id = ? AND item_id = ?";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, !currentlyAvailable);
            statement.setInt(2, restaurant.id);
            statement.setInt(3, SelectedItem);
            statement.executeUpdate();
            loadMenu();
        } catch (SQLException ex) {
            showError("Could not update item availability: " + ex.getMessage());
        }
    }

    /**
     * Confirms and deletes the selected menu item when no order reference prevents deletion.
     */
    private void removeMenuItem() {
        Restaurant restaurant = (Restaurant) restaurants.getSelectedItem();
        int row = menuTable.getSelectedRow();
        if (restaurant == null || row < 0) {
            showError("Select a menu item first.");
            return;
        }
        int itemId = ((Number) menuModel.getValueAt(row, 0)).intValue();
        String itemName = (String) menuModel.getValueAt(row, 1);
        int answer = JOptionPane.showConfirmDialog(this,
                "Remove \"" + itemName + "\" from this restaurant's menu?",
                "Remove Menu Item", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;

        String sql = "DELETE FROM menu_items WHERE item_id = ? AND restaurant_id = ?";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, itemId);
            statement.setInt(2, restaurant.id);
            statement.executeUpdate();
            loadMenu();
        } catch (SQLException ex) {
            if (ex.getSQLState() != null && ex.getSQLState().startsWith("23")) {
                showError("This item is part of an existing order, so it cannot be deleted. "
                        + "Mark it unavailable instead to hide it from customers.");
            } else {
                showError("Could not remove the menu item: " + ex.getMessage());
            }
        }
    }

    /**
     * Deletes a managed restaurant and its menu in a transaction only when it has no order history.
     */
    private void removeRestaurant() {
        Restaurant restaurant = (Restaurant) restaurants.getSelectedItem();
        if (restaurant == null) {
            showError("Select a restaurant first.");
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this,
                "Permanently remove \"" + restaurant.name + "\" and its menu items?",
                "Remove Restaurant", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;

        String checkOrders = "SELECT EXISTS (SELECT 1 FROM orders WHERE restaurant_id = ?)";
        String deleteItems = "DELETE FROM menu_items WHERE restaurant_id = ?";
        String deleteRestaurant = "DELETE FROM restaurants WHERE restaurant_id = ? AND manager_id = ?";
        try (Connection connection = DBConnection.connect()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement check = connection.prepareStatement(checkOrders)) {
                    check.setInt(1, restaurant.id);
                    try (ResultSet result = check.executeQuery()) {
                        if (result.next() && result.getBoolean(1)) {
                            connection.rollback();
                            showError("This restaurant has existing orders and cannot be removed, "
                                    + "so order history is preserved.");
                            return;
                        }
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement(deleteItems)) {
                    statement.setInt(1, restaurant.id);
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(deleteRestaurant)) {
                    statement.setInt(1, restaurant.id);
                    statement.setInt(2, manager.getUserId());
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("The restaurant was not found under this manager account.");
                    }
                }
                connection.commit();
                loadRestaurants();
            } catch (SQLException ex) {
                connection.rollback();
                showError("Could not remove the restaurant: " + ex.getMessage());
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException ex) {
            showError("Could not remove the restaurant: " + ex.getMessage());
        }
    }

    /**
     * Closes this screen and restores sign in.
     */
    private void signOut() {
        dispose();
        signIn.setVisible(true);
    }

    /**
     * Displays a validation or database error in the screen's message dialog.
     *
     * @param message notification or validation message to display or store
     */
    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Manager Dashboard", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Stores a restaurant identifier and display name for the manager restaurant selector.
     *
     * @since 0.0.1-SNAPSHOT
     */
    private static final class Restaurant {
        /**
         * Stored id value used by Restaurant.
         */
        private final int id;
        /**
         * Stored name value used by Restaurant.
         */
        private final String name;
        /**
         * Creates the Restaurant instance using the supplied collaborators and stored values.
         *
         * @param id database identifier represented by this value object
         * @param name display name to store
         */
        private Restaurant(int id, String name) { this.id = id; this.name = name; }
        /**
         * Returns the display name used by Swing list and selector controls.
         *
         * @return the display name
         */
        @Override public String toString() { return name; }
    }
}
