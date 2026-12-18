import javax.swing.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ManagerScreenTest extends SwingTestSupport {
    @Test
    void managerCanAddEditAndRemoveCatalogItems() throws Exception {
        onEdt(() -> {
            ManagerDashboard screen = new ManagerDashboard(manager, new SignInterface());
            JTable table = (JTable) field(screen, "menuTable");
            assertEquals(1, table.getRowCount());
            assertFalse(table.getModel().isCellEditable(0, 0));
            click(screen, "Mark Available / Unavailable");
            messageContains("Select a menu item");
            table.setRowSelectionInterval(0, 0);
            click(screen, "Mark Available / Unavailable");
            assertEquals(0, db.scalar("SELECT count(*) FROM menu_items WHERE item_id=1 AND is_available"));
            table.setRowSelectionInterval(0, 0);
            click(screen, "Mark Available / Unavailable");
            assertEquals(1, db.scalar("SELECT count(*) FROM menu_items WHERE item_id=1 AND is_available"));
            forms.add(p -> fill(p, "", "wrong"));
            forms.add(p -> fill(p, "", "-1"));
            forms.add(p -> fill(p, "Snack", "5.50"));
            click(screen, "Add Menu Item");
            assertEquals(1, db.scalar("SELECT count(*) FROM menu_items WHERE name='Snack' AND price=5.50"));
            table.setRowSelectionInterval(1, 1);
            confirmation = JOptionPane.NO_OPTION;
            click(screen, "Remove Menu Item");
            assertEquals(3, db.scalar("SELECT count(*) FROM menu_items"));
            confirmation = JOptionPane.YES_OPTION;
            click(screen, "Remove Menu Item");
            assertEquals(2, db.scalar("SELECT count(*) FROM menu_items"));
            forms.add(p -> fill(p, "", "", "", "-1"));
            forms.add(p -> fill(p, "New Restaurant", "New Street 25", "Hebron", "2.00"));
            click(screen, "Add Restaurant");
            assertEquals(3, db.scalar("SELECT count(*) FROM restaurants"));
            JComboBox<?> restaurants = (JComboBox<?>) field(screen, "restaurants");
            restaurants.setSelectedIndex(2);
            assertEquals("New Restaurant", restaurants.getSelectedItem().toString());
            click(screen, "Remove Restaurant");
            assertEquals(2, db.scalar("SELECT count(*) FROM restaurants"));
            click(screen, "Orders and Deliveries");
            assertTrue(java.util.Arrays.stream(java.awt.Window.getWindows()).anyMatch(w -> w instanceof DeliveryInterface));
            click(screen, "Sign Out");
            assertFalse(screen.isDisplayable());
        });
    }

    @Test
    void existingOrdersPreventDeletingTheirCatalog() throws Exception {
        new OrderService(db::open).placeOrder(customer, 1, java.util.Collections.singletonMap(1, 1), "Main Street 12", "Hebron");
        onEdt(() -> {
            ManagerDashboard screen = new ManagerDashboard(manager, new SignInterface());
            JTable table = (JTable) field(screen, "menuTable");
            table.setRowSelectionInterval(0, 0);
            click(screen, "Remove Menu Item");
            messageContains("part of an existing order");
            click(screen, "Remove Restaurant");
            messageContains("existing orders");
            assertEquals(2, db.scalar("SELECT count(*) FROM restaurants"));
            assertEquals(2, db.scalar("SELECT count(*) FROM menu_items"));
        });
    }

    @Test
    void emptyCatalogAndDatabaseErrorsShowUsefulMessages() throws Exception {
        db.execute("DELETE FROM menu_items; DELETE FROM restaurants");
        onEdt(() -> {
            ManagerDashboard screen = new ManagerDashboard(manager, new SignInterface());
            click(screen, "Add Menu Item");
            click(screen, "Remove Restaurant");
            click(screen, "Remove Menu Item");
            messageContains("Set up a restaurant");
            forms.add(p -> fill(p, "First", "Main Street 12", "Hebron", "0"));
            call(screen, "promptForFirstRestaurant");
            assertEquals(1, db.scalar("SELECT count(*) FROM restaurants"));
            db.execute("ALTER TABLE restaurants RENAME COLUMN manager_id TO hidden_manager_id");
            assertEquals(false, call(screen, "loadRestaurants"));
            messageContains("restaurant ownership");
        });
    }

    @Test
    void invalidOrCancelledCatalogEditsDoNotChangeTheDatabase() throws Exception {
        onEdt(() -> {
            ManagerDashboard screen = new ManagerDashboard(manager, new SignInterface());
            forms.add(p -> fill(p, "Restaurant", "", "Hebron", "0"));
            forms.add(p -> fill(p, "Restaurant", "Main Street", "", "0"));
            forms.add(p -> fill(p, "Restaurant", "Main Street", "Hebron", "-1"));
            click(screen, "Add Restaurant");
            messageContains("non-negative minimum order");
            assertEquals(3, messages.stream().filter(m -> m.contains("non-negative minimum order")).count());
            assertEquals(2, db.scalar("SELECT count(*) FROM restaurants"));

            forms.add(p -> fill(p, "Snack", "-1"));
            click(screen, "Add Menu Item");
            messageContains("non-negative price");
            assertEquals(2, db.scalar("SELECT count(*) FROM menu_items"));

            confirmation = JOptionPane.NO_OPTION;
            click(screen, "Remove Restaurant");
            assertEquals(2, db.scalar("SELECT count(*) FROM restaurants"));
        });
    }

    @Test
    void menuRemovalReportsDatabaseErrorsWithoutClaimingItemWasOrdered() throws Exception {
        onEdt(() -> {
            ManagerDashboard screen = new ManagerDashboard(manager, new SignInterface());
            JTable table = (JTable) field(screen, "menuTable");
            table.setRowSelectionInterval(0, 0);
            db.execute("ALTER TABLE menu_items RENAME TO hidden_menu_items");
            click(screen, "Remove Menu Item");
            messageContains("Could not remove the menu item");
            assertFalse(messages.stream().anyMatch(m -> m.contains("part of an existing order")));
            assertEquals(2, db.scalar("SELECT count(*) FROM hidden_menu_items"));
        });
    }
}
