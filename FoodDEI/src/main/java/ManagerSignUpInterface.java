import java.sql.Connection;
import java.sql.SQLException;
import javax.swing.JPanel;

public class ManagerSignUpInterface extends AbstractSignUpInterface {
    public ManagerSignUpInterface(SignUpInterface selector) {
        super("Manager", selector);
        finishForm();
    }

    @Override
    protected void addRoleFields(JPanel panel) {
        // Managers need only the shared account information.
    }

    @Override
    protected void insertRoleProfile(Connection connection, int userId) throws SQLException {
        // Manager details are stored in the users table.
    }
}
