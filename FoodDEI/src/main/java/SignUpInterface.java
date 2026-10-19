import javax.swing.JFrame;
public class SignUpInterface extends JFrame {
    private final SignInterface signIn;

    public SignUpInterface() {
        this(new SignInterface());
    }

    public SignUpInterface(SignInterface signIn) {
        this.signIn = java.util.Objects.requireNonNull(signIn);
        setTitle("Sign Up - Choose Account Type");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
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
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent event) {
                returnToSignIn();
            }
        });
        pack();
        setLocationRelativeTo(signIn);
    }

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

    public void returnToSignIn() {
        dispose();
        signIn.setVisible(true);
    }
}
