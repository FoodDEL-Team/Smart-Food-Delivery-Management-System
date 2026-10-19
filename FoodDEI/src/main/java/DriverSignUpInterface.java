import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

public class DriverSignUpInterface extends AbstractSignUpInterface {
    private String phone;
    private String driverType;
    private final JTextField phoneField = new JTextField(22);
    private final JComboBox<String> driverTypeBox = new JComboBox<String>(
            new String[] { "Bicycle", "Motorcycle", "Car", "ElectricVehicle" });

    public DriverSignUpInterface(SignUpInterface selector) {
        super("Driver", selector);
        finishForm();
    }

    @Override
    protected void addRoleFields(JPanel panel) {
        addField("Phone:", phoneField);
        addField("Vehicle type:", driverTypeBox);
    }

    @Override
    protected void prepareRoleProfile() {
        phone = phoneField.getText().trim();
        if (phone.isEmpty()) {
            throw new IllegalArgumentException("Phone number is required for drivers.");
        }
        driverType = (String) driverTypeBox.getSelectedItem();
    }

    @Override
    protected void insertRoleProfile(Connection connection, int userId) throws SQLException {
        String sql = "INSERT INTO drivers (name, phone, driver_type) "
                + "SELECT name, ?, ? FROM users WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, phone);
            statement.setString(2, driverType);
            statement.setInt(3, userId);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("The driver profile could not be created.");
            }
        }
    }
}
