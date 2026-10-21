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
import javax.swing.table.DefaultTableModel;


public class CustomerBrowseInterface extends JFrame {
    private final SignInterface signIn;
    private final DefaultListModel<Restaurant> restaurantModel = new DefaultListModel<Restaurant>();
    private final JList<Restaurant> restaurantList = new JList<Restaurant>(restaurantModel);
    private final JLabel details = new JLabel("Choose a restaurant to view its menu.");
    private final DefaultTableModel menuModel = new DefaultTableModel(
            new Object[] { "Menu Item", "Price" }, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };

    public CustomerBrowseInterface(User customer, SignInterface signIn) {
        this.signIn = signIn;
        setTitle("Restaurants and Menus");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));
        restaurantList.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        add(new JScrollPane(restaurantList), BorderLayout.WEST);
        JTable menuTable = new JTable(menuModel);
        JPanel center = new JPanel(new BorderLayout(6, 6));
        center.add(details, BorderLayout.NORTH);
        center.add(new JScrollPane(menuTable), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
        JButton signOut = new JButton("Sign Out");
        JPanel bottom = new JPanel(new GridLayout(1, 1));
        bottom.add(signOut);
        add(bottom, BorderLayout.SOUTH);
        restaurantList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) loadMenu();
        });
        signOut.addActionListener(event -> {
            dispose();
            signIn.setVisible(true);
        });
        setSize(700, 440);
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
        String sql = "SELECT name, price FROM menu_items WHERE restaurant_id = ? "
                + "AND is_available = TRUE ORDER BY name";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, restaurant.id);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) menuModel.addRow(new Object[] {
                        result.getString("name"), result.getBigDecimal("price") });
            }
        } catch (SQLException ex) {
            showError("Could not load menu: " + ex.getMessage());
        }
    }

    private String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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
