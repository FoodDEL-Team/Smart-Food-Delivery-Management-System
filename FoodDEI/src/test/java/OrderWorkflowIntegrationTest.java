import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;

public class OrderWorkflowIntegrationTest {

    private static final User CUSTOMER = new User(1, "Customer", "customer@test", "Customer");
    private static final User MANAGER = new User(2, "Manager", "manager@test", "Manager");
    private static final User OTHER_MANAGER = new User(3, "Other", "other@test", "Manager");
    private static final User DRIVER = new User(4, "Driver", "driver@test", "Driver");

    @Test
    void completeOrderWorkflow() throws Exception {
        try (TestDatabase db = new TestDatabase()) {
            db.execute("INSERT INTO users (user_id,name,email,password_hash,role) VALUES "
                    + "(1,'Customer','customer@test','unused','Customer'),(2,'Manager','manager@test','unused','Manager'),"
                    + "(3,'Other','other@test','unused','Manager'),(4,'Driver','driver@test','unused','Driver')");
            db.execute("INSERT INTO restaurants (restaurant_id,manager_id,name,address,delivery_zone,minimum_order) "
                    + "VALUES (1,2,'Test Restaurant','Main Street 12','Hebron',0)");
            db.execute("INSERT INTO menu_items (item_id,restaurant_id,name,price) VALUES (1,1,'Meal',10.10)");
            db.execute("INSERT INTO drivers (user_id,name,phone,driver_type,distance_to_restaurant,average_speed,location_restaurant_id) "
                    + "VALUES (4,'Driver','123','Car',1,40,1)");
            OrderService orders = new OrderService(db::open);
            DeliveryService deliveries = new DeliveryService(db::open, new DatabaseNotificationService());
            PaymentService payments = new PaymentService(db::open);

            for (String type : new String[] { "Standard", "Express", "Scheduled" }) {
                for (String pricing : new String[] { "Normal Pricing", "Peak-Hour Pricing", "Express Delivery Pricing", "Promotional Pricing" }) {
                    int id = orders.placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 2), "Main Street 12", "Hebron",
                            pricing, type, "Scheduled".equals(type) ? LocalDateTime.now().plusDays(1) : null);
                    check(db.scalar("SELECT count(*) FROM payments WHERE order_id=" + id + " AND status='Pending'") == 1,
                            "Checkout creates a cash payment");
                    reject(() -> deliveries.assignDriver(MANAGER, id, "Nearest Driver"));
                    reject(() -> deliveries.setDistance(OTHER_MANAGER, id, new BigDecimal("5")));
                    deliveries.setDistance(MANAGER, id, new BigDecimal("5.00"));
                    BigDecimal fee = new BigDecimal("10.00");
                    if ("Peak-Hour Pricing".equals(pricing)) fee = new BigDecimal("12.00");
                    if ("Express Delivery Pricing".equals(pricing)) fee = new BigDecimal("15.00");
                    if ("Express".equals(type)) fee = fee.add(new BigDecimal("5.00"));
                    BigDecimal expected = new BigDecimal("20.20").add(fee);
                    BigDecimal discount = "Promotional Pricing".equals(pricing)
                            ? expected.multiply(new BigDecimal("0.10")).setScale(2, java.math.RoundingMode.HALF_UP)
                            : new BigDecimal("0.00");
                    expected = expected.subtract(discount);
                    OrderService.OrderSummary summary = orders.listOrders(CUSTOMER).get(0);
                    check(summary.total.compareTo(expected) == 0, "Final bill for " + type + " / " + pricing);
                    check(summary.deliveryFee.compareTo(fee) == 0 && summary.discount.compareTo(discount) == 0,
                            "Fee and discount match the bill");
                    check(type.equals(summary.orderType) && (summary.scheduledFor != null) == "Scheduled".equals(type),
                            "Order type and scheduled date persist");
                    BigDecimal finalBill = expected;
                    reject(() -> payments.setCashPaid(MANAGER, id, true));
                    deliveries.changeStatus(MANAGER, id, "Confirmed");
                    reject(() -> deliveries.assignDriver(MANAGER, id, "Nearest Driver"));
                    deliveries.changeStatus(MANAGER, id, "Preparing");
                    deliveries.changeStatus(MANAGER, id, "Ready");
                    deliveries.assignDriver(MANAGER, id, "Nearest Driver");
                    reject(() -> deliveries.setDistance(MANAGER, id, new BigDecimal("6")));
                    reject(() -> deliveries.changeStatus(MANAGER, id, "Out for Delivery"));
                    deliveries.changeDriverStatus(DRIVER, id, "Out for Delivery");
                    reject(() -> deliveries.changeStatus(MANAGER, id, "Delivered"));
                    deliveries.changeDriverStatus(DRIVER, id, "Delivered");
                    reject(() -> payments.processCash(OTHER_MANAGER, id, finalBill));
                    reject(() -> payments.processCash(MANAGER, id, finalBill.add(BigDecimal.ONE)));
                    payments.processCash(MANAGER, id, finalBill);
                    check("Paid".equals(orders.listOrders(CUSTOMER).get(0).paymentStatus), "Delivered order paid");
                    reject(() -> payments.processCash(MANAGER, id, finalBill));
                    reject(() -> payments.setCashPaid(OTHER_MANAGER, id, false));
                    payments.setCashPaid(MANAGER, id, false);
                    check(db.scalar("SELECT count(*) FROM payments WHERE order_id=" + id
                            + " AND status='Pending' AND paid_at IS NULL") == 1, "Unpaid clears the payment time");
                    payments.setCashPaid(MANAGER, id, true);
                    payments.setCashPaid(MANAGER, id, true);
                    check(db.scalar("SELECT count(*) FROM payments WHERE order_id=" + id
                            + " AND status='Paid' AND paid_at IS NOT NULL AND amount=" + finalBill.toPlainString()) == 1,
                            "Paid records the final bill and a payment time");
                    check(db.scalar("SELECT count(*) FROM notifications WHERE order_id=" + id) == 17,
                            "Order updates notify the customer, restaurant and assigned driver");
                    check(db.scalar("SELECT count(*) FROM drivers WHERE status='Available'") == 1, "Driver released after delivery");
                }
            }
            reject(() -> orders.placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 2), "Main Street 12", "Hebron",
                    "Normal Pricing", "Scheduled", LocalDateTime.now().minusDays(1)));
            reject(() -> orders.placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 2), "Main Street 12", "Hebron",
                    "Normal Pricing", "Scheduled"));
            reject(() -> orders.placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 2), "Main Street 12", "Hebron",
                    "Normal Pricing", "Standard", LocalDateTime.now().plusDays(1)));
            int pending = orders.placeOrder(CUSTOMER, 1, Collections.singletonMap(1, 2), "Main Street 12", "Hebron");
            reject(() -> deliveries.setDistance(MANAGER, pending, new BigDecimal("-1")));
            reject(() -> deliveries.setDistance(MANAGER, pending, new BigDecimal("1.001")));
            db.execute("DELETE FROM payments WHERE order_id=" + pending);
            reject(() -> deliveries.setDistance(MANAGER, pending, new BigDecimal("5")));
            check(db.scalar("SELECT count(*) FROM orders WHERE order_id=" + pending + " AND delivery_distance IS NULL") == 1,
                    "Missing payment rolls back distance and bill changes");
            orders.cancelOrder(CUSTOMER, pending);
            reject(() -> deliveries.setDistance(MANAGER, pending, new BigDecimal("5")));
            check(db.scalar("SELECT count(*) FROM orders") == 13, "Database updates preserve existing orders");

        }
    }

    private interface Operation { void run() throws Exception; }
    private static void reject(Operation operation) throws Exception {
        assertThrows(IllegalArgumentException.class, operation::run);
    }
    private static void check(boolean result, String message) {
        assertTrue(result, message);
    }
}
