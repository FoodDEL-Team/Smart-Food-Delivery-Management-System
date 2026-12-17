import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;

/**
 * Provides the shared Swing registration form, input validation, BCrypt hashing and transactional account creation. Subclasses add role specific fields and persist any role profile.
 *
 * @since 0.0.1-SNAPSHOT
 */
public abstract class AbstractSignUpInterface extends JFrame {
    private static final Pattern EMAIL_LOCAL_PART =
            Pattern.compile("[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL_DOMAIN_LABEL =
            Pattern.compile("[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL_TOP_LEVEL_DOMAIN =
            Pattern.compile("[A-Z]{2,63}", Pattern.CASE_INSENSITIVE);

    /**
     * Registration role selector restored on back navigation.
     */
    private final SignUpInterface roleSelector;
    /**
     * Stored application or observer audience role.
     */
    private final String role;
    /**
     * Swing name field control used by this screen.
     */
    private final JTextField nameField = new JTextField(22);
    /**
     * Swing email field control used by this screen.
     */
    private final JTextField emailField = new JTextField(22);
    /**
     * Swing password field control used by this screen.
     */
    private final JPasswordField passwordField = new JPasswordField(22);
    /**
     * Swing confirm password field control used by this screen.
     */
    private final JPasswordField confirmPasswordField = new JPasswordField(22);
    /**
     * Swing create button control used by this screen.
     */
    private final JButton createButton = new JButton("Create Account");
    /**
     * Container holding shared and role specific registration fields.
     */
    private final JPanel fieldsPanel = new JPanel(new GridBagLayout());
    /**
     * Next grid row available in the shared form.
     */
    private int row;
    /**
     * Whether an account creation worker is currently active.
     */
    private boolean saving;

    /**
     * Creates the AbstractSignUpInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param role application role or selected registration role
     * @param roleSelector registration role selector to return to
     */
    protected AbstractSignUpInterface(String role, SignUpInterface roleSelector) {
        this.role = role;
        this.roleSelector = roleSelector;
        setTitle(role + " Sign Up");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        addField("Full name:", nameField);
        addField("Email:", emailField);
        addField("Password:", passwordField);
        addField("Confirm password:", confirmPasswordField);
    }

    /**
     * Adds role specific controls and navigation actions, then sizes and positions the shared registration form.
     */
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

    /**
     * Adds a label and input component to the next row of the shared registration form.
     *
     * @param label text label for the form field
     * @param field Swing input component to add
     */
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

    /**
     * Adds this registration role's extra controls; roles without extra fields leave the form unchanged.
     *
     * @param panel container for role specific registration controls
     */
    protected abstract void addRoleFields(JPanel panel);

    /**
     * Inserts a linked driver profile for driver registration; customer and manager implementations require no additional profile row.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param userId database user identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    protected abstract void insertRoleProfile(Connection connection, int userId)
            throws SQLException;

    /**
     * Validates and captures role specific form values on the event dispatch thread before account persistence.
     */
    protected void prepareRoleProfile() {
    }

    /**
     * Returns the stored account or registration role.
     *
     * @return the stored role
     */
    protected String getRole() {
        return role;
    }

    /**
     * Validates shared form inputs, hashes the password and saves account plus role profile in a background transaction.
     */
    private void createAccount() {
        String name = nameField.getText().trim();
        String email = emailField.getText().trim().toLowerCase(Locale.ROOT);
        char[] password = passwordField.getPassword();
        char[] confirmation = confirmPasswordField.getPassword();
        if (name.isEmpty() || password.length == 0
                || confirmation.length == 0 || !isValidEmailFormat(email)) {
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
                try (Connection connection = DBConnection.connect()) {
                    connection.setAutoCommit(false);
                    try {
                        if (emailExists(connection, email)) {
                            throw new IllegalArgumentException(
                                    "This email is already registered. Use another email or sign in.");
                        }
                        String passwordHash = org.mindrot.jbcrypt.BCrypt.hashpw(
                                plainPassword, org.mindrot.jbcrypt.BCrypt.gensalt());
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
                try {
                    get();
                    finishSaving();
                    JOptionPane.showMessageDialog(AbstractSignUpInterface.this,
                            "Account created. You can now sign in.", "Sign Up Complete",
                            JOptionPane.INFORMATION_MESSAGE);
                    dispose();
                    roleSelector.returnToSignIn();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    finishSaving();
                    showError("Account creation was interrupted. Please try again.");
                } catch (ExecutionException ex) {
                    finishSaving();
                    Throwable cause = ex.getCause();
                    String message = cause == null ? null : cause.getMessage();
                    if (cause instanceof SQLException && ((SQLException) cause).getSQLState() != null
                            && ((SQLException) cause).getSQLState().startsWith("23")) {
                        message = "This email is already registered. Use another email or sign in.";
                    }
                    showError(message == null
                            ? "Could not create the account. Check the database connection settings."
                            : message);
                }
            }
        }.execute();
    }

    /**
     * Clears the saving flag and reenables account submission.
     */
    private void finishSaving() {
        saving = false;
        createButton.setEnabled(true);
    }

    /**
     * Checks whether a case insensitive email lookup finds an existing user.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param email account email value
     * @return true when the email lookup finds a user
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    private boolean emailExists(Connection connection, String email) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM users WHERE LOWER(email) = LOWER(?)")) {
            statement.setString(1, email);
            try (java.sql.ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    /**
     * Checks the email length, local part and each domain label.
     *
     * @param email account email value
     * @return true when the form's email checks pass
     */
    private static boolean isValidEmailFormat(String email) {
        if (email.length() > 254 || email.startsWith(".") || email.contains("..")) {
            return false;
        }

        int separator = email.indexOf('@');
        if (separator <= 0 || !EMAIL_LOCAL_PART.matcher(email.substring(0, separator)).matches()) {
            return false;
        }

        String[] labels = email.substring(separator + 1).split("\\.", -1);
        int lastLabel = labels.length - 1;
        if (lastLabel == 0 || !EMAIL_TOP_LEVEL_DOMAIN.matcher(labels[lastLabel]).matches()) {
            return false;
        }
        for (int i = 0; i < lastLabel; i++) {
            if (!EMAIL_DOMAIN_LABEL.matcher(labels[i]).matches()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Stores the shared account fields and returns the generated user identifier.
     *
     * @param connection existing JDBC connection whose transaction remains owned by the caller
     * @param name display name or supported policy name, as required by this operation
     * @param email account email value
     * @param passwordHash BCrypt password hash to store
     * @return the generated database user identifier
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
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

    /**
     * Overwrites password character arrays and clears the two password controls.
     *
     * @param password plain password value or characters to validate or clear
     * @param confirmation confirmation password characters to clear
     */
    private void clearPasswords(char[] password, char[] confirmation) {
        Arrays.fill(password, '\0');
        Arrays.fill(confirmation, '\0');
        passwordField.setText("");
        confirmPasswordField.setText("");
    }

    /**
     * Displays a validation or database error in the screen's message dialog.
     *
     * @param message notification or validation message to display or store
     */
    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Sign Up Error", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Closes the role form and restores the selector when no account save is active.
     */
    private void returnToRoleSelector() {
        if (saving) {
            return;
        }
        dispose();
        roleSelector.setLocationRelativeTo(null);
        roleSelector.setVisible(true);
    }
}
