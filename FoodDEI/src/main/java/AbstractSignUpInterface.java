import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/** Shared form and persistence behavior for the concrete account signup screens. */
public abstract class AbstractSignUpInterface extends JFrame {
    private final SignUpInterface roleSelector;
    private final String role;
    private final JTextField nameField = new JTextField(22);
    private final JTextField emailField = new JTextField(22);
    private final JPasswordField passwordField = new JPasswordField(22);
    private final JPasswordField confirmPasswordField = new JPasswordField(22);
    private final JButton createButton = new JButton("Create Account");
    private final JPanel fieldsPanel = new JPanel(new GridBagLayout());
    private int row;
    private boolean saving;

    protected AbstractSignUpInterface(String role, SignUpInterface roleSelector) {
        this.role = role;
        this.roleSelector = roleSelector;
        setTitle(role + " Sign Up");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                returnToRoleSelector();
            }
        });
        addField("Full name:", nameField);
        addField("Email:", emailField);
        addField("Password:", passwordField);
        addField("Confirm password:", confirmPasswordField);
    }

    /** Called by each concrete screen after its own fields have been initialized. */
    protected final void finishForm() {
        addRoleFields(fieldsPanel);

        JButton backButton = new JButton("Back");
        JPanel actions = new JPanel();
        actions.add(backButton);
        actions.add(createButton);
        add(fieldsPanel, BorderLayout.CENTER);
        add(actions, BorderLayout.SOUTH);
        backButton.addActionListener(event -> returnToRoleSelector());
        createButton.addActionListener(event -> createAccount());
        getRootPane().setDefaultButton(createButton);
        pack();
        setLocationRelativeTo(roleSelector);
    }

    protected void addField(String label, java.awt.Component field) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(7, 10, 7, 10);
        constraints.anchor = GridBagConstraints.LINE_END;
        constraints.gridx = 0;
        constraints.gridy = row;
        fieldsPanel.add(new JLabel(label), constraints);
        constraints = new GridBagConstraints();
        constraints.insets = new Insets(7, 10, 7, 10);
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        constraints.gridx = 1;
        constraints.gridy = row++;
        fieldsPanel.add(field, constraints);
    }

    protected abstract void addRoleFields(JPanel panel);

    protected abstract void insertRoleProfile(Connection connection, int userId)
            throws SQLException;

    /** Validate and snapshot role fields on the Swing event thread. */
    protected void prepareRoleProfile() {
    }

    protected String getRole() {
        return role;
    }

    private void createAccount() {
        String name = nameField.getText().trim();
        String email = emailField.getText().trim();
        char[] password = passwordField.getPassword();
        char[] confirmation = confirmPasswordField.getPassword();
        if (name.isEmpty() || email.isEmpty() || password.length == 0
                || confirmation.length == 0 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            showError("Enter a name, a valid email, and a password in both password fields.");
            clearPasswords(password, confirmation);
            return;
        }
        if (!Arrays.equals(password, confirmation)) {
            showError("The passwords do not match.");
            clearPasswords(password, confirmation);
            return;
        }
        final String plainPassword = new String(password);
        clearPasswords(password, confirmation);
        try {
            prepareRoleProfile();
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
            return;
        }
        saving = true;
        createButton.setEnabled(false);

        new javax.swing.SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                String passwordHash = org.mindrot.jbcrypt.BCrypt.hashpw(
                        plainPassword, org.mindrot.jbcrypt.BCrypt.gensalt());
                try (Connection connection = DBConnection.connect()) {
                    connection.setAutoCommit(false);
                    try {
                        int userId = insertUser(connection, name, email, passwordHash);
                        insertRoleProfile(connection, userId);
                        connection.commit();
                    } catch (SQLException | RuntimeException failure) {
                        connection.rollback();
                        throw failure;
                    }
                }
                return null;
            }

            @Override
            protected void done() {
                createButton.setEnabled(true);
                saving = false;
                try {
                    get();
                    JOptionPane.showMessageDialog(AbstractSignUpInterface.this,
                            "Account created. You can now sign in.", "Sign Up Complete",
                            JOptionPane.INFORMATION_MESSAGE);
                    dispose();
                    roleSelector.returnToSignIn();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showError("Account creation was interrupted. Please try again.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    String message = cause == null ? null : cause.getMessage();
                    if (cause instanceof SQLException && ((SQLException) cause).getSQLState() != null
                            && ((SQLException) cause).getSQLState().startsWith("23")) {
                        message = "That email is already registered, or the account type is not enabled in the database schema.";
                    }
                    showError(message == null
                            ? "Could not create the account. Check the database connection settings."
                            : message);
                }
            }
        }.execute();
    }

    private int insertUser(Connection connection, String name, String email,
                           String passwordHash) throws SQLException {
        String sql = "INSERT INTO users (name, email, password_hash, role) "
                + "VALUES (?, ?, ?, ?) RETURNING user_id";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, passwordHash);
            statement.setString(4, role);
            try (java.sql.ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("The database did not return the new user ID.");
                }
                return result.getInt("user_id");
            }
        }
    }

    private void clearPasswords(char[] password, char[] confirmation) {
        Arrays.fill(password, '\0');
        Arrays.fill(confirmation, '\0');
        passwordField.setText("");
        confirmPasswordField.setText("");
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Sign Up Error", JOptionPane.ERROR_MESSAGE);
    }

    private void returnToRoleSelector() {
        if (saving) {
            return;
        }
        dispose();
        roleSelector.setLocationRelativeTo(null);
        roleSelector.setVisible(true);
    }
}
