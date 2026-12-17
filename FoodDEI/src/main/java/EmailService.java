import jakarta.mail.*;
import jakarta.mail.internet.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Sends plain text messages through Gmail SMTP with STARTTLS on port 587.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class EmailService {

    /**
     * Logs desktop email configuration diagnostics.
     */
    private static final Logger LOGGER = Logger.getLogger(EmailService.class.getName());
    /**
     * Credentials loaded when the desktop application starts.
     */
    private static volatile Properties localCredentials = new Properties();
    /**
     * Configured SMTP sender.
     */
    private final String username;
    /**
     * Configured SMTP app password.
     */
    private final String password;

    /**
     * Creates the EmailService instance with its default application configuration.
     */
    public EmailService() {
        String environmentUser = System.getenv("FOODDEI_SMTP_USERNAME");
        String environmentPassword = System.getenv("FOODDEI_SMTP_PASSWORD");
        Properties settings = localCredentials;
        if (hasValue(environmentUser) || hasValue(environmentPassword)) {
            username = environmentUser;
            password = environmentPassword;
        } else {
            username = settings.getProperty("FOODDEI_SMTP_USERNAME");
            password = settings.getProperty("FOODDEI_SMTP_PASSWORD");
        }
    }

    /**
     * Loads local credentials when the desktop app is started from its module or repository root.
     */
    static void loadLocalCredentials() {
        Path path = Paths.get(".smtp.properties");
        if (!Files.isRegularFile(path)) {
            path = Paths.get("FoodDEI", ".smtp.properties");
        }
        Properties settings = new Properties();
        if (Files.isRegularFile(path)) {
            try (InputStream input = Files.newInputStream(path)) {
                settings.load(input);
            } catch (IOException | IllegalArgumentException ex) {
                LOGGER.warning("FoodDEI could not read its local SMTP settings.");
            }
        }
        localCredentials = settings;
        if (!new EmailService().isConfigured()) {
            LOGGER.warning("FoodDEI email is disabled because SMTP credentials are incomplete.");
        }
    }

    /**
     * Checks whether both SMTP environment credentials are nonblank.
     *
     * @return true when both SMTP credentials are present
     */
    public boolean isConfigured() {
        if (hasValue(username) && hasValue(password)) {
            return true;
        } else {
            return false;
        }
    }

    /**
     * Checks whether an SMTP setting is present and nonblank.
     *
     * @param value configured setting value
     * @return true when the value contains non-whitespace characters
     */
    private static boolean hasValue(String value) {
        if (value != null && !value.trim().isEmpty()) {
            return true;
        } else {
            return false;
        }
    }

    /**
     * Sends a plain text message using configured Gmail SMTP credentials and STARTTLS.
     *
     * @param to recipient email address
     * @param subject email subject text
     * @param body plain text email body
     * @throws MessagingException if SMTP is unconfigured, address parsing fails or email delivery fails
     */
    public void sendEmail(String to, String subject, String body) throws MessagingException {
        if (!isConfigured()) {
            throw new MessagingException("SMTP credentials are not configured.");
        }

        Properties props = new Properties();

        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.host", "smtp.gmail.com");
        props.put("mail.smtp.port", "587");
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");

        Session session = Session.getInstance(props, new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });

        Message message = new MimeMessage(session);
        message.setFrom(new InternetAddress(username));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, true));
        message.setSubject(subject);
        message.setText(body);
        Transport.send(message);
    }

}
