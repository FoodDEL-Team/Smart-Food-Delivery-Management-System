import jakarta.mail.MessagingException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificationServiceIntegrationTest {
    private static final User CUSTOMER = new User(1, "Customer", "customer@example.test", "Customer");
    private static final String SUBJECT = "Food Delivery Order Update";

    @Test
    void configuredSenderRecordsSuccessfulAndFailedDeliveries() throws Exception {
        try (TestDatabase db = new TestDatabase()) {
            int order = createOrder(db);
            EmailService sender = mock(EmailService.class);
            when(sender.isConfigured()).thenReturn(true);
            doThrow(new MessagingException("Test delivery failed"))
                    .when(sender).sendEmail(CUSTOMER.getEmail(), SUBJECT, "Delivery failed");
            EmailNotificationService notifications = new EmailNotificationService(sender);

            try (Connection connection = db.open()) {
                notifications.send(connection, order, "Delivery succeeded");
                notifications.send(connection, order, "Delivery failed");
            }

            verify(sender).sendEmail(CUSTOMER.getEmail(), SUBJECT, "Delivery succeeded");
            verify(sender).sendEmail(CUSTOMER.getEmail(), SUBJECT, "Delivery failed");
            assertEquals(1, db.scalar("SELECT count(*) FROM notifications WHERE recipient_user_id=1"
                    + " AND recipient_role='Customer' AND message='Delivery succeeded' AND status='Sent'"));
            assertEquals(1, db.scalar("SELECT count(*) FROM notifications WHERE recipient_user_id=1"
                    + " AND message='Delivery failed' AND status='Failed'"));
        }
    }

    @Test
    void blankRecipientIsRecordedAsFailedWithoutSendingEmail() throws Exception {
        try (TestDatabase db = new TestDatabase()) {
            int order = createOrder(db);
            db.execute("UPDATE users SET email='   ' WHERE user_id=1");
            EmailService sender = mock(EmailService.class);
            when(sender.isConfigured()).thenReturn(true);

            try (Connection connection = db.open()) {
                new EmailNotificationService(sender).send(connection, order, "No email address");
            }

            verify(sender).isConfigured();
            org.mockito.Mockito.verifyNoMoreInteractions(sender);
            assertEquals(1, db.scalar("SELECT count(*) FROM notifications"
                    + " WHERE message='No email address' AND status='Failed'"));
        }
    }

    @Test
    void databaseNotificationsWorkWithoutSmtpAndRejectMissingOrders() throws Exception {
        try (TestDatabase db = new TestDatabase()) {
            int order = createOrder(db);
            EmailService sender = mock(EmailService.class);
            EmailNotificationService mail = new EmailNotificationService(sender);
            DatabaseNotificationService database = new DatabaseNotificationService();
            try (Connection connection = db.open()) {
                assertThrows(SQLException.class, () -> mail.send(connection, -1, "Missing order"));
                verifyNoInteractions(sender);
                assertThrows(SQLException.class, () -> database.send(connection, -1, "Missing order"));
                mail.send(connection, order, "SMTP disabled");
                new EmailNotificationService(null).send(connection, order, "No SMTP sender");
                database.send(connection, order, "In-app only");
            }
            assertEquals(3, db.scalar("SELECT count(*) FROM notifications WHERE recipient_user_id=1"
                    + " AND status='Pending' AND message IN ('SMTP disabled','No SMTP sender','In-app only')"));
        }
    }

    private static int createOrder(TestDatabase db) throws SQLException {
        db.execute("INSERT INTO users (user_id, name, email, password_hash, role) VALUES "
                + "(1,'Customer','customer@example.test','unused','Customer'),"
                + "(2,'Manager','manager@example.test','unused','Manager')");
        db.execute("INSERT INTO restaurants (restaurant_id, manager_id, name, address, delivery_zone)"
                + " VALUES (1,2,'Restaurant','Main Street 12','Hebron')");
        db.execute("INSERT INTO menu_items (item_id, restaurant_id, name, price) VALUES (1,1,'Meal',10)");
        return new OrderService(db::open).placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 1),
                "Main Street 12", "Hebron");
    }
}
