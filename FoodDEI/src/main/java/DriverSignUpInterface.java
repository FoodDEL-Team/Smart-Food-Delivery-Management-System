import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

/**
 * Registers a driver account and inserts a drivers profile linked by user_id. Phone and vehicle type are collected as role specific inputs.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DriverSignUpInterface extends AbstractSignUpInterface {
    /**
     * Validated driver phone value captured before background persistence.
     */
    private String phone;
    /**
     * Selected driver vehicle policy.
     */
    private DriverType driverType;
    /**
     * Swing phone field control used by this screen.
     */
    private final JTextField phoneField = new JTextField(22);
    /**
     * Swing driver type box control used by this screen.
     */
    private final JComboBox<DriverType> driverTypeBox = new JComboBox<DriverType>(DriverType.options());

    /**
     * Creates the DriverSignUpInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param selector registration role selector to return to
     */
    public DriverSignUpInterface(SignUpInterface selector) {
        super("Driver", selector);
        finishForm();
    }

    /**
     * Adds this registration role's extra controls; roles without extra fields leave the form unchanged.
     *
     * @param panel container for role specific registration controls
     */
    @Override
    protected void addRoleFields(JPanel panel) {
        addField("Phone:", phoneField);
        addField("Vehicle type:", driverTypeBox);
    }

    /**
     * Validates and captures role specific form values on the event dispatch thread before account persistence.
     */
    @Override
    protected void prepareRoleProfile() {
        phone = phoneField.getText().trim();
        if (phone.isEmpty()) {
            throw new IllegalArgumentException("Phone number is required for drivers.");
        }
        driverType = (DriverType) driverTypeBox.getSelectedItem();
        if (driverType == null) throw new IllegalArgumentException("Select a driver type.");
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
        String sql = "INSERT INTO drivers (user_id, name, phone, driver_type) "
                + "SELECT user_id, name, ?, ? FROM users WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, phone);
            statement.setString(2, driverType.getName());
            statement.setInt(3, userId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("The driver profile could not be created.");
            }
        }
    }
}
