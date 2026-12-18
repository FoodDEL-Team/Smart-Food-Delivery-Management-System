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

    @Test
    void driverEditRequiresCompleteDetailsAndRejectsABusyDriver() throws Exception {
        registerDriverForScreen();
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager);
            JTable drivers = (JTable) field(screen, "driverTable");
            drivers.setRowSelectionInterval(0, 0);
            click(screen, "Edit Selected Driver");
            assertTrue(messages.isEmpty());

            forms.add(p -> fill(p, "New Name", "", "1", "40", ""));
            click(screen, "Edit Selected Driver");
            messageContains("name and phone");

            forms.add(p -> fill(p, "New Name", "123", "1", "0", ""));
            click(screen, "Edit Selected Driver");
            messageContains("speed above zero");

            messages.clear();
            forms.add(p -> fill(p, "New Name", "123", "1000000", "40", ""));
            click(screen, "Edit Selected Driver");
            messageContains("valid distances");

            forms.add(p -> {
                fill(p, "New Name", "123", "1", "40", "");
                components(p, JComboBox.class).get(2).setSelectedIndex(-1);
            });
            click(screen, "Edit Selected Driver");
            messageContains("Add a restaurant first");

            forms.add(p -> {
                fill(p, "New Name", "123", "1", "40", "");
                components(p, JComboBox.class).get(0).setSelectedIndex(-1);
            });
            click(screen, "Edit Selected Driver");
            messageContains("Select a driver type");

            db.execute("UPDATE drivers SET status='Busy' WHERE user_id=3");
            forms.add(p -> fill(p, "New Name", "123", "1", "40", ""));
            click(screen, "Edit Selected Driver");
            messageContains("driver is busy");
            assertEquals(1, db.scalar("SELECT count(*) FROM drivers WHERE name='Driver' AND status='Busy'"));
        });
    }

    @Test
    void electricDriverEditKeepsReferenceRestaurantAndStoresRange() throws Exception {
        registerDriverForScreen();
        db.execute("UPDATE drivers SET location_restaurant_id=2 WHERE user_id=3");
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager);
            JTable drivers = (JTable) field(screen, "driverTable");
            drivers.setRowSelectionInterval(0, 0);
            forms.add(p -> {
                List<JComboBox> choices = components(p, JComboBox.class);
                assertEquals("B Restaurant", choices.get(2).getSelectedItem().toString());
                choices.get(0).setSelectedItem(findVehicle(choices.get(0), "ElectricVehicle"));
                fill(p, "Driver", "123456", "1", "40", "12");
            });
            click(screen, "Edit Selected Driver");
            assertEquals(1, db.scalar("SELECT count(*) FROM drivers WHERE user_id=3"
                    + " AND driver_type='ElectricVehicle' AND location_restaurant_id=2 AND max_distance=12"));
        });
    }

    private static Object findVehicle(JComboBox<?> choices, String name) {
        for (int i = 0; i < choices.getItemCount(); i++) {
            if (name.equals(choices.getItemAt(i).toString())) return choices.getItemAt(i);
        }
        throw new AssertionError("Missing vehicle: " + name);
    }

    private void registerDriverForScreen() throws Exception {
        db.execute("INSERT INTO users (user_id,name,email,password_hash,role) "
                + "VALUES (3,'Driver','driver@test','unused','Driver')");
        db.execute("INSERT INTO drivers (user_id,name,phone,driver_type) VALUES (3,'Driver','123456','Car')");
    }
}
