import java.util.*;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class CustomerScreenTest extends SwingTestSupport {
    @Test
    void customerCanBuildCartPlaceOrderAndCancelIt() throws Exception {
        onEdt(() -> {
            CustomerBrowseInterface screen = new CustomerBrowseInterface(customer, new SignInterface());
            List<JTable> tables = components(screen, JTable.class);
            JTable menu = tables.get(0), cart = tables.get(1);
            assertEquals(1, menu.getRowCount());
            assertFalse(menu.getModel().isCellEditable(0, 0));
            click(screen, "Add to Cart");
            messageContains("Select a menu item");
            menu.setRowSelectionInterval(0, 0);
            click(screen, "Add to Cart");
            click(screen, "Add to Cart");
            assertEquals(2, cart.getValueAt(0, 2));
            assertFalse(cart.getModel().isCellEditable(0, 0));
            JList<?> restaurants = (JList<?>) field(screen, "restaurantList");
            restaurants.setSelectedIndex(1);
            menu.setRowSelectionInterval(0, 0);
            click(screen, "Add to Cart");
            messageContains("another restaurant");
            click(screen, "Remove Selected Item");
            messageContains("Select an item");
            cart.setRowSelectionInterval(0, 0);
            click(screen, "Remove Selected Item");
            assertEquals(0, cart.getRowCount());
            menu.setRowSelectionInterval(0, 0);
            click(screen, "Add to Cart");
            // The spinner editor is also a text field; checkout fields are last.
            List<JTextField> fields = components(screen, JTextField.class);
            fields.get(fields.size()-3).setText("Main Street 12");
            fields.get(fields.size()-2).setText("Hebron");
            click(screen, "Place Order");
            messageContains("placed successfully");
            assertEquals(1, db.scalar("SELECT count(*) FROM orders WHERE status='Pending'"));
            assertEquals(0, cart.getRowCount());
            click(screen, "Place Order");
            messageContains("at least one item");
            click(screen, "My Orders");
            CustomerOrdersInterface orders = null;
            for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof CustomerOrdersInterface) orders = (CustomerOrdersInterface) w;
            assertNotNull(orders);
            JTable orderTable = components(orders, JTable.class).get(0);
            assertEquals(1, orderTable.getRowCount());
            assertFalse(orderTable.getModel().isCellEditable(0, 0));
            click(orders, "My Notifications");
            orderTable.setRowSelectionInterval(0, 0);
            confirmation = JOptionPane.NO_OPTION;
            click(orders, "Cancel Pending Order");
            assertEquals(1, db.scalar("SELECT count(*) FROM orders WHERE status='Pending'"));
            confirmation = JOptionPane.YES_OPTION;
            click(orders, "Cancel Pending Order");
            click(orders, "Refresh");
            assertEquals("Cancelled", orderTable.getValueAt(0, 2));
            click(screen, "Sign Out");
            assertFalse(screen.isDisplayable());
        });
    }

    @Test
    void invalidQuantitiesAndScheduleAreRejected() throws Exception {
        onEdt(() -> {
            CustomerBrowseInterface screen = new CustomerBrowseInterface(customer, new SignInterface());
            JTable menu = components(screen, JTable.class).get(0);
            menu.setRowSelectionInterval(0, 0);
            JSpinner spinner = components(screen, JSpinner.class).get(0);
            ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setText("-1");
            click(screen, "Add to Cart");
            messageContains("positive whole quantity");
            spinner.setValue(1);
            click(screen, "Add to Cart");
            List<JComboBox> boxes = components(screen, JComboBox.class);
            boxes.get(1).setSelectedItem("Scheduled");
            click(screen, "Place Order");
            messageContains("yyyy-MM-dd HH:mm");
            assertThrows(IllegalArgumentException.class, () -> call(screen, "parseScheduledFor", "2027-02-30 12:00"));
            assertNotNull(call(screen, "parseScheduledFor", "2027-05-20 12:00"));
            boxes.get(1).setSelectedItem("Standard");
            assertEquals(0, db.scalar("SELECT count(*) FROM orders"));
        });
    }

    @Test
    void emptyAndBrokenCatalogsAreHandled() throws Exception {
        db.execute("UPDATE restaurants SET is_open=false");
        onEdt(() -> {
            CustomerBrowseInterface screen = new CustomerBrowseInterface(customer, new SignInterface());
            assertEquals(0, ((JList<?>) field(screen, "restaurantList")).getModel().getSize());
            db.execute("ALTER TABLE restaurants RENAME TO hidden_restaurants");
            call(screen, "loadRestaurants");
            messageContains("Could not load restaurants");
        });
    }
}
