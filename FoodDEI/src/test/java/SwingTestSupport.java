import java.awt.*;
import java.lang.reflect.*;
import java.sql.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.mockito.MockedStatic;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

public abstract class SwingTestSupport {
    protected TestDatabase db;
    protected final User customer = new User(1, "Customer", "customer@test", "Customer");
    protected final User manager = new User(2, "Manager", "manager@test", "Manager");
    protected final List<String> messages = new ArrayList<String>();
    protected final Queue<String> inputs = new ArrayDeque<String>();
    protected final Queue<Consumer<JPanel>> forms = new ArrayDeque<Consumer<JPanel>>();
    protected int confirmation = JOptionPane.YES_OPTION;
    private MockedStatic<DBConnection> connectionMock;
    private MockedStatic<JOptionPane> popupMock;

    @BeforeEach
    void prepareDatabaseAndPopups() throws Exception {
        db = new TestDatabase();
        db.execute("INSERT INTO users (user_id,name,email,password_hash,role) VALUES "
                + "(1,'Customer','customer@test','unused','Customer'),(2,'Manager','manager@test','unused','Manager')");
        db.execute("INSERT INTO restaurants (restaurant_id,manager_id,name,address,delivery_zone,minimum_order) VALUES "
                + "(1,2,'A Restaurant','Main Street 12','Hebron',0),(2,2,'B Restaurant','Other Street 15','Hebron',0)");
        db.execute("INSERT INTO menu_items (item_id,restaurant_id,name,price) VALUES (1,1,'Meal',10.00),(2,2,'Other Meal',12.00)");
        db.execute("SELECT setval('users_user_id_seq',2),setval('restaurants_restaurant_id_seq',2),setval('menu_items_item_id_seq',2)");
        String schema;
        try (Connection c = db.open(); Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT current_schema()")) {
            r.next(); schema = r.getString(1);
        }
        onEdt(() -> {
            connectionMock = mockStatic(DBConnection.class);
            connectionMock.when(DBConnection::connect).thenAnswer(call -> {
                Connection c = (Connection) call.callRealMethod();
                try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + schema); }
                return c;
            });
            popupMock = mockStatic(JOptionPane.class);
            popupMock.when(() -> JOptionPane.showMessageDialog(any(), any(), anyString(), anyInt()))
                    .thenAnswer(call -> { messages.add(String.valueOf((Object) call.getArgument(1))); return null; });
            popupMock.when(() -> JOptionPane.showMessageDialog(any(), any()))
                    .thenAnswer(call -> { messages.add(String.valueOf((Object) call.getArgument(1))); return null; });
            popupMock.when(() -> JOptionPane.showInputDialog(any(Component.class), any(Object.class)))
                    .thenAnswer(call -> inputs.poll());
            popupMock.when(() -> JOptionPane.showConfirmDialog(any(), any(), anyString(), anyInt()))
                    .thenAnswer(call -> answer(call.getArgument(1)));
            popupMock.when(() -> JOptionPane.showConfirmDialog(any(), any(), anyString(), anyInt(), anyInt()))
                    .thenAnswer(call -> answer(call.getArgument(1)));
        });
    }

    private int answer(Object content) {
        if (content instanceof JPanel) {
            Consumer<JPanel> next = forms.poll();
            if (next == null) return JOptionPane.CANCEL_OPTION;
            next.accept((JPanel) content);
            return JOptionPane.OK_OPTION;
        }
        return confirmation;
    }

    @AfterEach
    void closeWindowsAndDatabase() throws Exception {
        try {
            onEdt(() -> {
                for (Window w : Window.getWindows()) w.dispose();
                if (popupMock != null) popupMock.close();
                if (connectionMock != null) connectionMock.close();
            });
        } finally { if (db != null) db.close(); }
    }

    protected interface Action { void run() throws Exception; }
    protected void onEdt(Action action) throws Exception {
        final Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try { action.run(); } catch (Throwable ex) { failure[0] = ex; }
        });
        if (failure[0] instanceof Exception) throw (Exception) failure[0];
        if (failure[0] instanceof Error) throw (Error) failure[0];
    }

    protected static <T> List<T> components(Container parent, Class<T> type) {
        List<T> result = new ArrayList<T>();
        for (Component c : parent.getComponents()) {
            if (type.isInstance(c)) result.add(type.cast(c));
            if (c instanceof Container) result.addAll(components((Container) c, type));
        }
        return result;
    }

    protected static void click(Container window, String text) {
        for (JButton button : components(window, JButton.class)) {
            if (text.equals(button.getText())) { button.doClick(); return; }
        }
        fail("Button missing: " + text);
    }

    protected static Object field(Object object, String name) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            try {
                Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(object);
            } catch (NoSuchFieldException ex) { type = type.getSuperclass(); }
        }
        throw new NoSuchFieldException(name);
    }

    protected static Object call(Object object, String name, Object... args) throws Exception {
        Class<?> type = object.getClass();
        while (type != null) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name) && method.getParameterTypes().length == args.length) {
                    method.setAccessible(true);
                    try { return method.invoke(object, args); }
                    catch (InvocationTargetException ex) {
                        if (ex.getCause() instanceof Exception) throw (Exception) ex.getCause();
                        throw ex;
                    }
                }
            }
            type = type.getSuperclass();
        }
        throw new NoSuchMethodException(name);
    }

    protected void fill(JPanel panel, String... values) {
        List<JTextField> fields = components(panel, JTextField.class);
        assertEquals(values.length, fields.size());
        for (int i = 0; i < values.length; i++) fields.get(i).setText(values[i]);
    }

    protected void messageContains(String text) {
        assertTrue(messages.stream().anyMatch(m -> m.contains(text)), "Expected popup containing: " + text + "; got " + messages);
    }
}
