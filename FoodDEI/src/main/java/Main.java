
/**
 * Starts the Swing application by displaying SignInterface on the event dispatch thread.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class Main {

	/**
	 * Opens the sign in screen on the Swing event dispatch thread.
	 *
	 * @param args command line arguments, currently unused
	 */
	public static void main(String[] args) {
		 EmailService.loadLocalCredentials();
		 java.awt.EventQueue.invokeLater(() -> {
	            SignInterface signInterface = new SignInterface();
	            signInterface.setVisible(true);
	        });  
	}

}
