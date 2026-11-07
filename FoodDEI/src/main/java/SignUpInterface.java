import javax.swing.JFrame;
/**
 * Lets a user select Customer, Driver or Manager registration and navigate back to sign in.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class SignUpInterface extends JFrame {
    /**
     * Sign in screen restored when the user signs out.
     */
    private final SignInterface signIn;

    /**
     * Creates the SignUpInterface instance with its default application configuration. The constructor initializes the screen and may load its initial database records.
     */
    public SignUpInterface() {
        this(new SignInterface());
    }

    /**
     * Creates the SignUpInterface instance using the supplied collaborators and stored values. The constructor initializes the screen and may load its initial database records.
     *
     * @param signIn sign in screen to restore when navigating back
     */
    public SignUpInterface(SignInterface signIn) {
        this.signIn = java.util.Objects.requireNonNull(signIn);
        setTitle("Sign Up - Choose Account Type");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        javax.swing.JPanel panel = new javax.swing.JPanel(new java.awt.GridLayout(0, 1, 10, 10));
        panel.setBorder(javax.swing.BorderFactory.createEmptyBorder(20, 30, 20, 30));
        panel.add(new javax.swing.JLabel("Choose your account type"));
        for (String role : new String[] { "Customer", "Driver", "Manager" }) {
            javax.swing.JButton button = new javax.swing.JButton(role);
            button.addActionListener(event -> openForm(role));
            panel.add(button);
        }
        javax.swing.JButton back = new javax.swing.JButton("Back to Sign In");
        back.addActionListener(event -> returnToSignIn());
        panel.add(back);
        add(panel);
        pack();
        setLocationRelativeTo(signIn);
    }

    /**
     * Opens the registration form corresponding to the selected role.
     *
     * @param role application role or selected registration role
     */
    private void openForm(String role) {
        AbstractSignUpInterface form;
        switch (role) {
            case "Driver": form = new DriverSignUpInterface(this); break;
            case "Manager": form = new ManagerSignUpInterface(this); break;
            default: form = new CustomerSignUpInterface(this);
        }
        setVisible(false);
        form.setVisible(true);
    }

    /**
     * Closes registration selection and restores the sign in screen.
     */
    public void returnToSignIn() {
        dispose();
        signIn.setVisible(true);
    }
}
