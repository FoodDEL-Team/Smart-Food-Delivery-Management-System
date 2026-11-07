import java.util.*;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;

public class DeliveryScreenTest extends SwingTestSupport {
    @Test
    void cashPaymentActionDelegatesToMockedPaymentService() throws Exception {
        int id = new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        db.execute("UPDATE orders SET status='Delivered' WHERE order_id=" + id);
        PaymentService payments = mock(PaymentService.class);
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager,
                    new DeliveryService(db::open, new DatabaseNotificationService()), payments);
            JTable orders = (JTable) field(screen, "orderTable");
            orders.setRowSelectionInterval(0, 0);
            inputs.add("10.00");
            click(screen, "Record Cash Payment");
            try { verify(payments).processCash(manager, id, new BigDecimal("10.00")); }
            catch (Exception ex) { throw new AssertionError(ex); }
        });
    }

    @Test
    void managerCanManageDriverAndDeliverPaidOrderFromScreen() throws Exception {
        int id = new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager);
            JTable orders = (JTable) field(screen, "orderTable");
            JTable drivers = (JTable) field(screen, "driverTable");
            assertEquals(1, orders.getRowCount());
            assertFalse(orders.getModel().isCellEditable(0, 0));
            click(screen, "Assign Driver");
            messageContains("Select an order");
            click(screen, "Edit Selected Driver");
            messageContains("Select a driver");
            forms.add(p -> {
                fill(p, "Driver", "123456", "1", "40", "");
                components(p, JComboBox.class).get(0).setSelectedIndex(2);
            });
            click(screen, "Add Driver");
            assertEquals(1, drivers.getRowCount());
            assertEquals("Car", drivers.getValueAt(0, 3));
            assertFalse(drivers.getModel().isCellEditable(0, 0));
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
            orders.setRowSelectionInterval(0, 0);
            click(screen, "Assign Driver");
            assertEquals("Busy", drivers.getValueAt(0, 4));
            List<JComboBox> boxes = components(screen, JComboBox.class);
            for (String status : new String[] { "Preparing", "Ready", "Out for Delivery", "Delivered" }) {
                orders.setRowSelectionInterval(0, 0);
                boxes.get(1).setSelectedItem(status);
                click(screen, "Update Status");
                assertEquals(status, orders.getValueAt(0, 3));
            }
            orders.setRowSelectionInterval(0, 0);
            inputs.add("20");
            click(screen, "Record Cash Payment");
            assertEquals("Paid", orders.getValueAt(0, 9));
            assertEquals("Available", drivers.getValueAt(0, 4));
            click(screen, "Refresh");
        });
    }

    @Test
    void invalidDriverDistanceAndCashInputsShowErrors() throws Exception {
        new OrderService(db::open).placeOrder(customer, 1, Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        onEdt(() -> {
            DeliveryInterface screen = new DeliveryInterface(manager);
            JTable orders = (JTable) field(screen, "orderTable");
            orders.setRowSelectionInterval(0, 0);
            click(screen, "Set Delivery Distance"); // cancelled input
            inputs.add("-1"); click(screen, "Set Delivery Distance");
            messageContains("valid distances");
            inputs.add("1.001"); click(screen, "Set Delivery Distance");
            inputs.add("bad"); click(screen, "Record Cash Payment");
            click(screen, "Record Cash Payment"); // cancelled input
            forms.add(p -> fill(p, "", "", "1", "40", ""));
            click(screen, "Add Driver"); messageContains("name and phone");
            forms.add(p -> {
                fill(p, "Electric", "123", "1", "40", "");
                components(p, JComboBox.class).get(0).setSelectedIndex(3);
            });
            click(screen, "Add Driver"); messageContains("battery range");
            assertEquals(0, db.scalar("SELECT count(*) FROM drivers"));
            db.execute("ALTER TABLE drivers RENAME TO hidden_drivers");
            click(screen, "Refresh");
            assertFalse(messages.isEmpty());
        });
    }
}
