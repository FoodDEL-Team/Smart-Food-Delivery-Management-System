import java.sql.Connection;
import java.sql.SQLException;
import javax.swing.JPanel;

public class CustomerSignUpInterface extends AbstractSignUpInterface {
    public CustomerSignUpInterface(SignUpInterface selector) {
        super("Customer", selector);
        finishForm();
    }

    @Override
    protected void addRoleFields(JPanel panel) {
        // Customers need only the shared account information.
    }

    @Override
    protected void insertRoleProfile(Connection connection, int userId) throws SQLException {
        // Customer details are stored in the users table.
    }
}
