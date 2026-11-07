import java.sql.Connection;
import java.sql.SQLException;
import javax.swing.JPanel;

/**
 * Registers a manager using the shared account fields. Manager information is stored directly in users.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class ManagerSignUpInterface extends AbstractSignUpInterface {
    /**
     * Creates the ManagerSignUpInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param selector registration role selector to return to
     */
    public ManagerSignUpInterface(SignUpInterface selector) {
        super("Manager", selector);
        finishForm();
    }

    /**
     * Adds this registration role's extra controls; roles without extra fields leave the form unchanged.
     *
     * @param panel container for role specific registration controls
     */
    @Override
    protected void addRoleFields(JPanel panel) {
        // Managers need only the shared account information.
    }

    /**
     * Inserts a linked driver profile for driver registration; customer and manager implementations require no additional profile row.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param userId database user identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    @Override
    protected void insertRoleProfile(Connection connection, int userId) throws SQLException {
        // Manager details are stored in the users table.
    }
}
