import jakarta.mail.*;
import jakarta.mail.internet.*;

import java.util.Properties;

/**
 * Sends plain text messages through Gmail SMTP with STARTTLS on port 587. Credentials are read from FOODDEI_SMTP_USERNAME and FOODDEI_SMTP_PASSWORD.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class EmailService {

    /**
     * SMTP sender read from FOODDEI_SMTP_USERNAME.
     */
    private final String username = System.getenv("FOODDEI_SMTP_USERNAME");
    /**
     * SMTP credential read from FOODDEI_SMTP_PASSWORD.
     */
    private final String password = System.getenv("FOODDEI_SMTP_PASSWORD");

    /**
     * Creates the EmailService instance with its default application configuration.
     */
    public EmailService() {
    }

    /**
     * Checks whether both SMTP environment credentials are nonblank.
     *
     * @return true when both SMTP credentials are present
     */
    public boolean isConfigured() {
        return username != null && !username.trim().isEmpty()
                && password != null && !password.trim().isEmpty();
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

        // SMTP configuration
        Properties props = new Properties();

        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.host", "smtp.gmail.com"); // e.g., Gmail SMTP
        props.put("mail.smtp.port", "587");
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");
        props.put("mail.smtp.writetimeout", "10000");

        // Create a session with authentication
        Session session = Session.getInstance(props, new Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });

        // Build and send the email message.
        Message message = new MimeMessage(session);
        message.setFrom(new InternetAddress(username));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, true));
        message.setSubject(subject);
        message.setText(body);
        Transport.send(message);
    }

    /* Generate and Use an App Password
       1. Turn on 2-Step Verification for the sending Google account.
       2. Open Google Account Security and create an App Password for this application.
       Some university accounts disable app passwords or Gmail SMTP; ask university IT
       for the approved SMTP settings if this account cannot use smtp.gmail.com.
    */
}
