import jakarta.mail.*;
import jakarta.mail.internet.*;

import java.util.Properties;

public class EmailService {

    private final String username = System.getenv("FOODDEI_SMTP_USERNAME");
    private final String password = System.getenv("FOODDEI_SMTP_PASSWORD");

    public EmailService() {
    }

    public boolean isConfigured() {
        return username != null && !username.trim().isEmpty()
                && password != null && !password.trim().isEmpty();
    }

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
