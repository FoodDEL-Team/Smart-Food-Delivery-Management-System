import java.sql.*;
import javax.swing.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class AccountScreenTest extends SwingTestSupport {
    @Test
    void authenticationAcceptsOnlyValidPasswords() throws Exception {
        String hash = org.mindrot.jbcrypt.BCrypt.hashpw("secret", org.mindrot.jbcrypt.BCrypt.gensalt());
        db.execute("UPDATE users SET password_hash='" + hash + "' WHERE user_id=1");
        onEdt(() -> {
            SignInterface screen = new SignInterface();
            click(screen, "Sign In"); messageContains("cannot be empty");
            assertNull(call(screen, "authenticate", "missing@test", "secret"));
            assertNull(call(screen, "authenticate", "customer@test", "wrong"));
            User user = (User) call(screen, "authenticate", "customer@test", "secret");
            assertEquals(1, user.getUserId());
            assertEquals("Customer", user.getName());
            assertEquals("customer@test", user.getEmail());
            assertEquals("Customer", user.getRole());
            db.execute("UPDATE users SET password_hash='' WHERE user_id=1");
            assertNull(call(screen, "authenticate", "customer@test", "secret"));
            db.execute("UPDATE users SET password_hash='invalid' WHERE user_id=1");
            assertNull(call(screen, "authenticate", "customer@test", "secret"));
            call(screen, "showSignInError", (Object) null);
            messageContains("Could not sign in");
            click(screen, "Sign Up");
            assertTrue(java.util.Arrays.stream(java.awt.Window.getWindows()).anyMatch(w -> w instanceof SignUpInterface));
        });
    }

    @Test
    void signupFormsValidateDetailsAndSaveRoleProfiles() throws Exception {
        onEdt(() -> {
            SignUpInterface selector = new SignUpInterface();
            CustomerSignUpInterface form = new CustomerSignUpInterface(selector);
            click(form, "Create Account"); messageContains("valid email");
            ((JTextField) field(form, "nameField")).setText("New Customer");
            ((JTextField) field(form, "emailField")).setText("new@test.com");
            ((JPasswordField) field(form, "passwordField")).setText("secret");
            ((JPasswordField) field(form, "confirmPasswordField")).setText("different");
            click(form, "Create Account"); messageContains("do not match");
            assertEquals(0, ((JPasswordField) field(form, "passwordField")).getPassword().length);
            assertEquals("Customer", call(form, "getRole"));
            try (Connection c = db.open()) {
                int id = (Integer) call(form, "insertUser", c, "New Customer", "new@test.com", "test hash");
                call(form, "insertRoleProfile", c, id);
                assertTrue(id > 2);
                ManagerSignUpInterface managerForm = new ManagerSignUpInterface(selector);
                call(managerForm, "prepareRoleProfile");
                call(managerForm, "insertRoleProfile", c, 2);
                DriverSignUpInterface driver = new DriverSignUpInterface(selector);
                assertThrows(IllegalArgumentException.class, () -> call(driver, "prepareRoleProfile"));
                ((JTextField) field(driver, "phoneField")).setText("123456");
                call(driver, "prepareRoleProfile");
                call(driver, "insertRoleProfile", c, id);
                assertEquals(1, db.scalar("SELECT count(*) FROM drivers WHERE name='New Customer'"));
                assertThrows(SQLException.class, () -> call(driver, "insertRoleProfile", c, 999));
                click(driver, "Back");
                assertFalse(driver.isDisplayable());
                assertTrue(selector.isVisible());
                managerForm.dispose();
            }
            for (String role : new String[] { "Customer", "Manager", "Driver" }) click(selector, role);
            click(selector, "Back to Sign In");
            assertFalse(selector.isDisplayable());
        });
    }
}
