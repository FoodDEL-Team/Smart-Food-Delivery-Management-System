import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.concurrent.ExecutionException;
import javax.swing.JOptionPane;

public class SignInterface extends javax.swing.JFrame {

    public SignInterface() {
        initComponents();
    }

    @SuppressWarnings("unchecked")
    private void initComponents() {

        emailLabel = new javax.swing.JLabel();
        passwordLabel = new javax.swing.JLabel();
        emailField = new javax.swing.JTextField();
        passwordField = new javax.swing.JPasswordField();
        signUpPromptLabel = new javax.swing.JLabel();
        signUpButton = new javax.swing.JButton();
        signInButton = new javax.swing.JButton();
        titleLabel = new javax.swing.JLabel();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Sign In");

        emailLabel.setText("Email:");
        passwordLabel.setText("Password:");
        signUpPromptLabel.setText("Don't Have an Account?");
        titleLabel.setFont(new java.awt.Font("Segoe UI", 0, 18));
        titleLabel.setText("Sign In Interface");

        signUpButton.setText("Sign Up");
        signUpButton.addActionListener(
                this::signUpButtonActionPerformed
        );

        signInButton.setText("Sign In");
        signInButton.addActionListener(
                this::signInButtonActionPerformed
        );

        javax.swing.GroupLayout layout =
                new javax.swing.GroupLayout(getContentPane());

        getContentPane().setLayout(layout);

        layout.setHorizontalGroup(
            layout.createParallelGroup(
                javax.swing.GroupLayout.Alignment.LEADING
            ).addGroup(layout.createSequentialGroup()
                .addGap(59)
                .addGroup(layout.createParallelGroup(
                    javax.swing.GroupLayout.Alignment.TRAILING
                )
                    .addComponent(emailLabel)
                    .addComponent(passwordLabel))
                .addGap(18)
                .addGroup(layout.createParallelGroup(
                    javax.swing.GroupLayout.Alignment.LEADING,
                    false
                )
                    .addComponent(emailField)
                    .addComponent(passwordField,
                            javax.swing.GroupLayout.DEFAULT_SIZE,
                            210, Short.MAX_VALUE))
                .addContainerGap(57, Short.MAX_VALUE)
            ).addGroup(layout.createSequentialGroup()
                .addGap(87)
                .addComponent(signUpPromptLabel)
                .addPreferredGap(
                    javax.swing.LayoutStyle.ComponentPlacement.RELATED
                )
                .addComponent(signUpButton)
                .addContainerGap(57, Short.MAX_VALUE)
            ).addGroup(javax.swing.GroupLayout.Alignment.TRAILING,
                layout.createSequentialGroup()
                    .addContainerGap(0, Short.MAX_VALUE)
                    .addGroup(layout.createParallelGroup(
                        javax.swing.GroupLayout.Alignment.CENTER
                    )
                        .addComponent(titleLabel)
                        .addComponent(signInButton))
                    .addGap(141)
            )
        );

        layout.setVerticalGroup(
            layout.createSequentialGroup()
                .addGap(30)
                .addComponent(titleLabel)
                .addGap(26)
                .addGroup(layout.createParallelGroup(
                    javax.swing.GroupLayout.Alignment.BASELINE
                )
                    .addComponent(emailLabel)
                    .addComponent(emailField,
                            javax.swing.GroupLayout.PREFERRED_SIZE,
                            javax.swing.GroupLayout.DEFAULT_SIZE,
                            javax.swing.GroupLayout.PREFERRED_SIZE))
                .addGap(24)
                .addGroup(layout.createParallelGroup(
                    javax.swing.GroupLayout.Alignment.BASELINE
                )
                    .addComponent(passwordLabel)
                    .addComponent(passwordField,
                            javax.swing.GroupLayout.PREFERRED_SIZE,
                            javax.swing.GroupLayout.DEFAULT_SIZE,
                            javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(
                    javax.swing.LayoutStyle.ComponentPlacement.UNRELATED
                )
                .addGroup(layout.createParallelGroup(
                    javax.swing.GroupLayout.Alignment.BASELINE
                )
                    .addComponent(signUpPromptLabel)
                    .addComponent(signUpButton))
                .addGap(33)
                .addComponent(signInButton)
                .addContainerGap(60, Short.MAX_VALUE)
        );

        pack();
        setLocationRelativeTo(null);
    }

    private void signInButtonActionPerformed(
            java.awt.event.ActionEvent evt) {

        String email = emailField.getText().trim();
        char[] passwordChars = passwordField.getPassword();

        if (email.isEmpty() || passwordChars.length == 0) {
            java.util.Arrays.fill(passwordChars, '\0');
            JOptionPane.showMessageDialog(
                    this,
                    "Email and password cannot be empty.",
                    "Validation Error",
                    JOptionPane.ERROR_MESSAGE
            );
            return;
        }

        String password = new String(passwordChars);
        java.util.Arrays.fill(passwordChars, '\0');
        signInButton.setEnabled(false);
        signUpButton.setEnabled(false);

        new javax.swing.SwingWorker<User, Void>() {
            @Override
            protected User doInBackground() throws Exception {
                return authenticate(email, password);
            }

            @Override
            protected void done() {
                signInButton.setEnabled(true);
                signUpButton.setEnabled(true);
                try {
                    User user = get();
                    if (user == null) {
                        JOptionPane.showMessageDialog(
                                SignInterface.this,
                                "Invalid email or password.",
                                "Sign In Failed",
                                JOptionPane.ERROR_MESSAGE
                        );
                        passwordField.setText("");
                        return;
                    }

                    passwordField.setText("");
                    setVisible(false);
                    if ("Manager".equals(user.getRole())) {
                        new ManagerDashboard(user, SignInterface.this).setVisible(true);
                    } else if ("Driver".equals(user.getRole())) {
                        new DriverDashboard(user, SignInterface.this).setVisible(true);
                    } else {
                        new CustomerBrowseInterface(user, SignInterface.this).setVisible(true);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    showSignInError("Sign-in was interrupted. Please try again.");
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    showSignInError(cause == null
                            ? "Could not sign in. Check the database connection settings."
                            : cause.getMessage());
                }
            }
        }.execute();
    }

    private User authenticate(String email, String password) throws SQLException {
        String sql = "SELECT user_id, name, role, password_hash FROM users WHERE LOWER(email) = LOWER(?)";
        try (Connection connection = DBConnection.connect();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) {
                    return null;
                }

                String storedHash = results.getString("password_hash");
                if (storedHash == null || storedHash.isEmpty()) {
                    return null;
                }

                try {
                    return org.mindrot.jbcrypt.BCrypt.checkpw(password, storedHash)
                            ? new User(results.getInt("user_id"), results.getString("name"),
                                    email, results.getString("role")) : null;
                } catch (IllegalArgumentException invalidHash) {
                    // Treat malformed/non-BCrypt hashes as invalid credentials.
                    return null;
                }
            }
        }
    }

    private void showSignInError(String message) {
        JOptionPane.showMessageDialog(
                this,
                message == null ? "Could not sign in. Check the database connection settings." : message,
                "Sign In Error",
                JOptionPane.ERROR_MESSAGE
        );
        passwordField.setText("");
    }

    private void signUpButtonActionPerformed(
            java.awt.event.ActionEvent evt) {

        SignUpInterface signUpInterface = new SignUpInterface(this);
        signUpInterface.setLocationRelativeTo(this);
        setVisible(false);
        signUpInterface.setVisible(true);
    }

    private javax.swing.JLabel emailLabel;
    private javax.swing.JLabel passwordLabel;
    private javax.swing.JTextField emailField;
    private javax.swing.JPasswordField passwordField;
    private javax.swing.JLabel signUpPromptLabel;
    private javax.swing.JButton signUpButton;
    private javax.swing.JButton signInButton;
    private javax.swing.JLabel titleLabel;
}


