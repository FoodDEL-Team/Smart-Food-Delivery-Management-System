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


public class CustomerBrowseInterface extends JFrame {
    private final SignInterface signIn;
    private final User customer;
    private final OrderService orders = new OrderService();
    private final Map<Integer, Integer> cart = new LinkedHashMap<Integer, Integer>();
    private final Map<Integer, String> cartNames = new LinkedHashMap<Integer, String>();
    private final Map<Integer, BigDecimal> cartPrices = new LinkedHashMap<Integer, BigDecimal>();
    private Integer cartRestaurantId;
    private final DefaultTableModel cartModel = new DefaultTableModel(
            new Object[] { "Item ID", "Item", "Quantity", "Subtotal" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JLabel cartTotal = new JLabel("Estimated total: 0.00");
    private final DefaultListModel<Restaurant> restaurantModel = new DefaultListModel<Restaurant>();
    private final JList<Restaurant> restaurantList = new JList<Restaurant>(restaurantModel);
    private final JLabel details = new JLabel("Choose a restaurant to view its menu.");
    private final DefaultTableModel menuModel = new DefaultTableModel(
            new Object[] { "Item ID", "Menu Item", "Price" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };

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
            "Normal Pricing", "Peak-Hour Pricing", "Express Delivery Pricing", "Promotional Pricing" });
        javax.swing.JComboBox<String> orderType = new javax.swing.JComboBox<String>(new String[] {
            "Standard", "Express", "Scheduled" });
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
            boolean scheduled = "Scheduled".equals(orderType.getSelectedItem());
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
        addItem.addActionListener(event -> {
            int row = menuTable.getSelectedRow();
            Restaurant restaurant = restaurantList.getSelectedValue();
            if (row < 0 || restaurant == null) { showError("Select a menu item first."); return; }
            if (cartRestaurantId != null && cartRestaurantId != restaurant.id) {
                showError("Remove the items in your cart before ordering from another restaurant."); return;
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
        });
        removeItem.addActionListener(event -> {
            int row = cartTable.getSelectedRow();
            if (row < 0) { showError("Select an item in your cart."); return; }
            int id = ((Number) cartModel.getValueAt(row, 0)).intValue();
            cart.remove(id); cartNames.remove(id); cartPrices.remove(id);
            if (cart.isEmpty()) cartRestaurantId = null;
            refreshCart();
        });
        placeOrder.addActionListener(event -> {
            try {
                int id = orders.placeOrder(customer, cartRestaurantId == null ? 0 : cartRestaurantId,
                        cart, address.getText(), zone.getText(), (String) pricing.getSelectedItem(),
                        (String) orderType.getSelectedItem(),
                        "Scheduled".equals(orderType.getSelectedItem()) ? parseScheduledFor(scheduledFor.getText()) : null);
                cart.clear(); cartNames.clear(); cartPrices.clear(); cartRestaurantId = null;
                refreshCart();
                JOptionPane.showMessageDialog(this, "Order #" + id + " placed successfully. Status: Pending. "
                        + "The delivery fee and final bill will be updated when the restaurant enters the delivery distance.");
            } catch (IllegalArgumentException | SQLException ex) { showError(ex.getMessage()); }
        });
        myOrders.addActionListener(event -> new CustomerOrdersInterface(customer, orders).setVisible(true));
        setSize(950, 700);
        setLocationRelativeTo(null);
        loadRestaurants();
    }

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

    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private LocalDateTime parseScheduledFor(String value) {
        try {
            DateTimeFormatter format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                    .withResolverStyle(ResolverStyle.STRICT);
            return LocalDateTime.parse(value == null ? "" : value.trim(), format);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Enter a scheduled delivery time as yyyy-MM-dd HH:mm.");
        }
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Restaurant Catalog", JOptionPane.ERROR_MESSAGE);
    }

    private static final class Restaurant {
        private final int id;
        private final String name;
        private final String address;
        private final String zone;
        private final String minimumOrder;
        private Restaurant(int id, String name, String address, String zone, String minimumOrder) {
            this.id = id; this.name = name; this.address = address;
            this.zone = zone; this.minimumOrder = minimumOrder;
        }
        @Override public String toString() { return name; }
    }
}
