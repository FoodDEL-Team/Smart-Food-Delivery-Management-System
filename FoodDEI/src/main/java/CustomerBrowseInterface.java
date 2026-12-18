import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.swing.DefaultListModel;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JButton;
import javax.swing.JTextField;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.table.DefaultTableModel;


/**
 * Displays open restaurants and available menu items, maintains a single restaurant cart, and submits customer orders with pricing and scheduling choices.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class CustomerBrowseInterface extends JFrame {
    private static final String SCHEDULED_ORDER_TYPE = "Scheduled";

    /**
     * Sign in screen restored when the user signs out.
     */
    private final SignInterface signIn;
    /**
     * Customer whose orders or cart are managed.
     */
    private final transient User customer;
    /**
     * Order service or order table model used by this screen.
     */
    private transient OrderService orders;

    /**
     * Recreates the order service when needed after deserialization.
     *
     * @return the service used by this screen
     */
    private OrderService orderService() {
        if (orders == null) orders = new OrderService();
        return orders;
    }
    /**
     * Menu item identifiers mapped to accumulated cart quantities.
     */
    private final Map<Integer, Integer> cart = new LinkedHashMap<Integer, Integer>();
    /**
     * Display names for items currently in the cart.
     */
    private final Map<Integer, String> cartNames = new LinkedHashMap<Integer, String>();
    /**
     * Displayed item prices used for the cart estimate.
     */
    private final Map<Integer, BigDecimal> cartPrices = new LinkedHashMap<Integer, BigDecimal>();
    /**
     * Restaurant to which the nonempty cart belongs, or null for an empty cart.
     */
    private Integer cartRestaurantId;
    /**
     * Read only cart table model.
     */
    private final DefaultTableModel cartModel = new DefaultTableModel(
            new Object[] { "Item ID", "Item", "Quantity", "Subtotal" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    /**
     * Label displaying the estimated food subtotal.
     */
    private final JLabel cartTotal = new JLabel("Estimated total: 0.00");
    /**
     * List model of open restaurants available to customers.
     */
    private final DefaultListModel<Restaurant> restaurantModel = new DefaultListModel<Restaurant>();
    /**
     * Swing list used to select a restaurant.
     */
    private final JList<Restaurant> restaurantList = new JList<Restaurant>(restaurantModel);
    /**
     * Label displaying the selected restaurant's catalog policies.
     */
    private final JLabel details = new JLabel("Choose a restaurant to view its menu.");
    /**
     * Read only menu table model.
     */
    private final DefaultTableModel menuModel = new DefaultTableModel(
            new Object[] { "Item ID", "Menu Item", "Price" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };

    /**
     * Creates the CustomerBrowseInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param customer signed in customer performing the operation
     * @param signIn sign in screen to restore when navigating back
     */
    public CustomerBrowseInterface(User customer, SignInterface signIn) {
        this.signIn = signIn;
        this.customer = customer;
        setTitle("Restaurants and Menus");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));
        restaurantList.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(restaurantList), BorderLayout.WEST);
        JTable menuTable = new JTable(menuModel);
        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.add(details, BorderLayout.NORTH);
        center.add(new JScrollPane(menuTable), BorderLayout.CENTER);
        JPanel shopping = new JPanel(new BorderLayout(6, 6));
        JPanel itemActions = new JPanel();
        JSpinner quantity = new JSpinner(new SpinnerNumberModel(1, 1, Integer.MAX_VALUE, 1));
        quantity.setEditor(new JSpinner.NumberEditor(quantity, "0"));
        JButton addItem = new JButton("Add to Cart");
        itemActions.add(new JLabel("Quantity:")); itemActions.add(quantity); itemActions.add(addItem);
        shopping.add(itemActions, BorderLayout.NORTH);
        JTable cartTable = new JTable(cartModel);
        JScrollPane cartScroll = new JScrollPane(cartTable);
        cartScroll.setPreferredSize(new java.awt.Dimension(500, 120));
        shopping.add(cartScroll, BorderLayout.CENTER);
        JPanel checkout = new JPanel(new GridLayout(0, 2, 6, 6));
        JTextField address = new JTextField();
        JTextField zone = new JTextField();
        javax.swing.JComboBox<String> pricing = new javax.swing.JComboBox<String>(new String[] {
            PricingStrategy.NORMAL, PricingStrategy.PEAK_HOUR, PricingStrategy.EXPRESS_DELIVERY, PricingStrategy.PROMOTIONAL });
        javax.swing.JComboBox<String> orderType = new javax.swing.JComboBox<String>(new String[] {
            "Standard", "Express", SCHEDULED_ORDER_TYPE });
        JLabel scheduledForLabel = new JLabel("Scheduled delivery (yyyy-MM-dd HH:mm):");
        JTextField scheduledFor = new JTextField();
        scheduledFor.setToolTipText("Enter a future local date and time, for example 2027-05-18 19:30");
        scheduledForLabel.setVisible(false);
        scheduledFor.setVisible(false);
        JButton removeItem = new JButton("Remove Selected Item");
        JButton placeOrder = new JButton("Place Order");
        checkout.add(new JLabel("Delivery address (street / building):")); checkout.add(address);
        checkout.add(new JLabel("Your delivery area:")); checkout.add(zone);
        checkout.add(new JLabel("Pricing strategy:")); checkout.add(pricing);
        checkout.add(new JLabel("Order type:")); checkout.add(orderType);
        checkout.add(scheduledForLabel); checkout.add(scheduledFor);
        checkout.add(new JLabel("Payment method:")); checkout.add(new JLabel("Cash"));
        checkout.add(cartTotal); checkout.add(removeItem);
        checkout.add(new JLabel("Final prices are checked at checkout.")); checkout.add(placeOrder);
        shopping.add(checkout, BorderLayout.SOUTH);
        orderType.addActionListener(event -> {
            boolean scheduled = SCHEDULED_ORDER_TYPE.equals(orderType.getSelectedItem());
            scheduledForLabel.setVisible(scheduled);
            scheduledFor.setVisible(scheduled);
            checkout.revalidate();
            checkout.repaint();
        });
        center.add(shopping, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);
        JButton signOut = new JButton("Sign Out");
        JPanel bottom = new JPanel(new GridLayout(1, 1));
        bottom.add(signOut);
        JButton myOrders = new JButton("My Orders");
        bottom.add(myOrders);
        add(bottom, BorderLayout.SOUTH);
        restaurantList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) loadMenu();
        });
        signOut.addActionListener(event -> {
            dispose();
            signIn.setVisible(true);
        });
        addItem.addActionListener(event -> addItemToCart(menuTable, quantity));
        removeItem.addActionListener(event -> removeItemFromCart(cartTable));
        placeOrder.addActionListener(event -> submitOrder(address, zone, pricing, orderType, scheduledFor));
        myOrders.addActionListener(event -> new CustomerOrdersInterface(customer, orderService()).setVisible(true));
        setSize(950, 700);
        setLocationRelativeTo(null);
        loadRestaurants();
    }

    private void addItemToCart(JTable menuTable, JSpinner quantity) {
        int row = menuTable.getSelectedRow();
        Restaurant restaurant = restaurantList.getSelectedValue();
        if (row < 0 || restaurant == null) { showError("Select a menu item first."); return; }
        if (cartRestaurantId != null) {
            if (cartRestaurantId != restaurant.id) {
                showError("Remove the items in your cart before ordering from another restaurant.");
                return;
            }
        }
        try {
            String entered = ((JSpinner.DefaultEditor) quantity.getEditor()).getTextField().getText().trim();
            if (!entered.matches("[0-9]+")) throw new IllegalArgumentException();
            quantity.commitEdit();
            int count = ((Number) quantity.getValue()).intValue();
            int id = ((Number) menuModel.getValueAt(row, 0)).intValue();
            int combined = Math.addExact(cart.containsKey(id) ? cart.get(id) : 0, count);
            if (count <= 0) throw new IllegalArgumentException();
            cart.put(id, combined);
            cartNames.put(id, (String) menuModel.getValueAt(row, 1));
            cartPrices.put(id, (BigDecimal) menuModel.getValueAt(row, 2));
            cartRestaurantId = restaurant.id;
            refreshCart();
        } catch (java.text.ParseException | IllegalArgumentException | ArithmeticException ex) {
            showError("Enter a valid positive whole quantity within the supported range.");
        }
    }

    private void removeItemFromCart(JTable cartTable) {
        int row = cartTable.getSelectedRow();
        if (row < 0) { showError("Select an item in your cart."); return; }
        int id = ((Number) cartModel.getValueAt(row, 0)).intValue();
        cart.remove(id); cartNames.remove(id); cartPrices.remove(id);
        if (cart.isEmpty()) cartRestaurantId = null;
        refreshCart();
    }

    private void submitOrder(JTextField address, JTextField zone, javax.swing.JComboBox<String> pricing,
                             javax.swing.JComboBox<String> orderType, JTextField scheduledFor) {
        try {
            int id = orderService().placeOrder(customer, cartRestaurantId == null ? 0 : cartRestaurantId,
                    cart, address.getText(), zone.getText(), (String) pricing.getSelectedItem(),
                    (String) orderType.getSelectedItem(),
                    SCHEDULED_ORDER_TYPE.equals(orderType.getSelectedItem()) ? parseScheduledFor(scheduledFor.getText()) : null);
            cart.clear(); cartNames.clear(); cartPrices.clear(); cartRestaurantId = null;
            refreshCart();
            JOptionPane.showMessageDialog(this, "Order #" + id + " placed successfully. Status: Pending. "
                    + "The delivery fee and final bill will be updated when the restaurant enters the delivery distance.");
        } catch (IllegalArgumentException | SQLException ex) { showError(ex.getMessage()); }
    }

    /**
     * Loads open restaurants and selects the first restaurant when available.
     */
    private void loadRestaurants() {
        restaurantModel.clear();
        String sql = "SELECT restaurant_id, name, address, delivery_zone, minimum_order "
                + "FROM restaurants WHERE is_open = TRUE ORDER BY name";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) restaurantModel.addElement(new Restaurant(
                    result.getInt("restaurant_id"), result.getString("name"),
                    result.getString("address"), result.getString("delivery_zone"),
                    result.getBigDecimal("minimum_order").toPlainString()));
            if (restaurantModel.isEmpty()) {
                details.setText("No open restaurants are available right now.");
                menuModel.setRowCount(0);
            } else {
                restaurantList.setSelectedIndex(0);
            }
        } catch (SQLException ex) {
            showError("Could not load restaurants: " + ex.getMessage());
        }
    }

    /**
     * Loads menu rows for the selected restaurant; the customer catalog includes only available items.
     */
    private void loadMenu() {
        menuModel.setRowCount(0);
        Restaurant restaurant = restaurantList.getSelectedValue();
        if (restaurant == null) return;
        details.setText("<html><b>" + escape(restaurant.name) + "</b> &nbsp; "
                + escape(restaurant.address) + " &nbsp; | &nbsp; Delivery zone: "
                + escape(restaurant.zone) + " &nbsp; | &nbsp; Minimum order: "
                + escape(restaurant.minimumOrder) + "</html>");
        String sql = "SELECT item_id, name, price FROM menu_items WHERE restaurant_id = ? "
                + "AND is_available = TRUE ORDER BY name";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, restaurant.id);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) menuModel.addRow(new Object[] {
                        result.getInt("item_id"), result.getString("name"), result.getBigDecimal("price") });
            }
        } catch (SQLException ex) {
            showError("Could not load menu: " + ex.getMessage());
        }
    }

    /**
     * Rebuilds the cart rows and estimated food subtotal from the current cart quantities and displayed prices.
     */
    private void refreshCart() {
        cartModel.setRowCount(0);
        BigDecimal total = new BigDecimal("0.00");
        for (Map.Entry<Integer, Integer> item : cart.entrySet()) {
            BigDecimal subtotal = cartPrices.get(item.getKey()).multiply(BigDecimal.valueOf(item.getValue()));
            cartModel.addRow(new Object[] { item.getKey(), cartNames.get(item.getKey()), item.getValue(), subtotal });
            total = total.add(subtotal);
        }
        cartTotal.setText("Estimated total: " + total.toPlainString());
    }

    /**
     * Escapes ampersand and angle bracket characters for the restaurant detail HTML label.
     *
     * @param value text value to escape, parse or normalize
     * @return the escaped label text
     */
    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * Parses a strict local date and time in yyyy-MM-dd HH:mm form.
     *
     * @param value text value to escape, parse or normalize
     * @return the parsed local delivery time
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    private LocalDateTime parseScheduledFor(String value) {
        try {
            DateTimeFormatter format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                    .withResolverStyle(ResolverStyle.STRICT);
            return LocalDateTime.parse(value == null ? "" : value.trim(), format);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Enter a scheduled delivery time as yyyy-MM-dd HH:mm.");
        }
    }

    /**
     * Displays a validation or database error in the screen's message dialog.
     *
     * @param message notification or validation message to display or store
     */
    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Restaurant Catalog", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Stores restaurant display data loaded by the customer catalog. The list label is the restaurant name.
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
         * Stored address value used by Restaurant.
         */
        private final String address;
        /**
         * Stored zone value used by Restaurant.
         */
        private final String zone;
        /**
         * Stored minimum order value used by Restaurant.
         */
        private final String minimumOrder;
        /**
         * Creates the Restaurant instance using the supplied collaborators and stored values.
         *
         * @param id database identifier represented by this value object
         * @param name display name to store
         * @param address delivery address supplied by the customer
         * @param zone delivery area to normalize
         * @param minimumOrder minimum order display value
         */
        private Restaurant(int id, String name, String address, String zone, String minimumOrder) {
            this.id = id; this.name = name; this.address = address;
            this.zone = zone; this.minimumOrder = minimumOrder;
        }
        /**
         * Returns the display name used by Swing list and selector controls.
         *
         * @return the display name
         */
        @Override public String toString() { return name; }
    }
}
