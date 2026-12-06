import java.util.*;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class DeliveryScreenTest extends SwingTestSupport {
    @Test
    void selectingPaidDelegatesToMockedPaymentService() throws Exception {
        int id = new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        db.execute("UPDATE orders SET status='Delivered' WHERE order_id=" + id);
        PaymentService payments = mock(PaymentService.class);
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager,
                    new DeliveryService(db::open, new DatabaseNotificationService()), payments);
            JTable orders = (JTable) field(screen, "orderTable");
            orders.setRowSelectionInterval(0, 0);
            JToggleButton cashPaid = (JToggleButton) field(screen, "cashPaid");
            cashPaid.doClick();
            verify(payments).setCashPaid(manager, id, true);
        });
    }

    @Test
    void managerPreparesOrderAndDriverDeliversItFromTheirScreens() throws Exception {
        int id = new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        registerDriverForScreen();
        db.execute("INSERT INTO drivers (name,phone,driver_type) VALUES ('Unregistered','987654','Car')");
        onEdt(() -> {
            DeliveryService deliveriesService = new DeliveryService(db::open, new DatabaseNotificationService());
            DeliveryInterface screen = new DeliveryInterface(manager, deliveriesService, new PaymentService(db::open));
            JTable orders = (JTable) field(screen, "orderTable");
            JTable drivers = (JTable) field(screen, "driverTable");
            assertEquals(1, orders.getRowCount());
            assertFalse(orders.getModel().isCellEditable(0, 0));
            click(screen, "Assign Driver");
            messageContains("Select an order");
            click(screen, "Edit Selected Driver");
            messageContains("Select a driver");
            assertEquals(1, drivers.getRowCount());
            assertEquals("Driver", drivers.getValueAt(0, 1));
            assertEquals("Car", drivers.getValueAt(0, 3));
            assertFalse(drivers.getModel().isCellEditable(0, 0));
            assertTrue(components(screen, JButton.class).stream()
                    .noneMatch(button -> "Add Driver".equals(button.getText())));
            drivers.setRowSelectionInterval(0, 0);
            forms.add(p -> {
                assertEquals("Car", components(p, JComboBox.class).get(0).getSelectedItem().toString());
                fill(p, "Updated Driver", "123456", "2", "50", "100");
            });
            click(screen, "Edit Selected Driver");
            assertEquals("Updated Driver", drivers.getValueAt(0, 1));
            orders.setRowSelectionInterval(0, 0);
            inputs.add("5");
            click(screen, "Set Delivery Distance");
            assertEquals(20, db.scalar("SELECT total_amount FROM orders WHERE order_id=" + id));
            orders.setRowSelectionInterval(0, 0);
            click(screen, "Update Status");
            List<JComboBox> boxes = components(screen, JComboBox.class);
            assertEquals(3, boxes.get(1).getItemCount());
            for (String status : new String[] { "Preparing", "Ready" }) {
                orders.setRowSelectionInterval(0, 0);
                boxes.get(1).setSelectedItem(status);
                click(screen, "Update Status");
                assertEquals(status, orders.getValueAt(0, 3));
            }
            orders.setRowSelectionInterval(0, 0);
            click(screen, "Assign Driver");
            assertEquals("Busy", drivers.getValueAt(0, 4));

            DriverDashboard driverScreen = new DriverDashboard(
                    new User(3, "Updated Driver", "driver@test", "Driver"), null, deliveriesService);
            JTable deliveries = (JTable) field(driverScreen, "deliveryTable");
            JButton deliveryAction = (JButton) field(driverScreen, "deliveryAction");
            assertEquals(1, deliveries.getRowCount());
            assertFalse(deliveryAction.isVisible());
            deliveries.setRowSelectionInterval(0, 0);
            assertTrue(deliveryAction.isVisible());
            click(driverScreen, "Start Delivery");
            assertEquals("Out for Delivery", deliveries.getValueAt(0, 2));
            click(driverScreen, "Mark Delivered");
            assertEquals("Delivered", deliveries.getValueAt(0, 2));
            assertFalse(deliveryAction.isVisible());

            click(screen, "Refresh");
            orders.setRowSelectionInterval(0, 0);
            JToggleButton cashPaid = (JToggleButton) field(screen, "cashPaid");
            assertTrue(cashPaid.isEnabled());
            assertFalse(cashPaid.isSelected());
            assertEquals("Unpaid", orders.getValueAt(0, 9));
            cashPaid.doClick();
            assertEquals("Paid", orders.getValueAt(0, 9));
            assertTrue(cashPaid.isSelected());
            cashPaid.doClick();
            assertEquals("Unpaid", orders.getValueAt(0, 9));
            assertFalse(cashPaid.isSelected());
            assertEquals("Available", drivers.getValueAt(0, 4));
            click(screen, "Refresh");
        });
    }

    @Test
    void invalidDriverAndDistanceInputsShowErrorsAndUndeliveredCashCannotBeToggled() throws Exception {
        new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        registerDriverForScreen();
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager);
            JTable orders = (JTable) field(screen, "orderTable");
            orders.setRowSelectionInterval(0, 0);
            click(screen, "Set Delivery Distance");
            inputs.add("-1"); click(screen, "Set Delivery Distance");
            messageContains("valid distances");
            inputs.add("1.001"); click(screen, "Set Delivery Distance");
            assertFalse(((JToggleButton) field(screen, "cashPaid")).isEnabled());
            JTable drivers = (JTable) field(screen, "driverTable");
            drivers.setRowSelectionInterval(0, 0);
            forms.add(p -> fill(p, "", "", "1", "40", ""));
            click(screen, "Edit Selected Driver"); messageContains("name and phone");
            forms.add(p -> {
                fill(p, "Electric", "123", "1", "40", "");
                components(p, JComboBox.class).get(0).setSelectedIndex(3);
            });
            click(screen, "Edit Selected Driver"); messageContains("battery range");
            assertEquals(1, db.scalar("SELECT count(*) FROM drivers"));
            db.execute("ALTER TABLE drivers RENAME TO hidden_drivers");
            click(screen, "Refresh");
            assertFalse(messages.isEmpty());
        });
    }

    private void registerDriverForScreen() throws Exception {
        db.execute("INSERT INTO users (user_id,name,email,password_hash,role) "
                + "VALUES (3,'Driver','driver@test','unused','Driver')");
        db.execute("INSERT INTO drivers (user_id,name,phone,driver_type) VALUES (3,'Driver','123456','Car')");
    }
}
