import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ValidationTest {
    private final User customer = new User(1, "Customer", "c@test", "Customer");
    private final User manager = new User(2, "Manager", "m@test", "Manager");

    @Test
    void ordersRejectMissingCustomerAndInvalidCartEntries() {
        OrderService service = new OrderService();
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(null, 1, Collections.singletonMap(1,1), "Main Street 12", "Hebron"));
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(manager, 1, Collections.singletonMap(1,1), "Main Street 12", "Hebron"));
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, null, "Main Street 12", "Hebron"));
        Map<Integer,Integer> items = new HashMap<Integer,Integer>();
        items.put(null, 1);
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, items, "Main Street 12", "Hebron"));
        items.clear(); items.put(0, 1);
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, items, "Main Street 12", "Hebron"));
        items.clear(); items.put(1, null);
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, items, "Main Street 12", "Hebron"));
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, Collections.singletonMap(1,1), "Main Street 12", null));
    }

    @Test
    void cashRequiresManagerAndPositiveAmount() {
        PaymentService payments = new PaymentService();
        assertThrows(IllegalArgumentException.class, () -> payments.processCash(null, 1, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> payments.processCash(customer, 1, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> payments.processCash(manager, 1, null));
        assertThrows(IllegalArgumentException.class, () -> payments.processCash(manager, 1, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> payments.processCash(manager, 1, new BigDecimal("-1")));
    }

    @Test
    void missingAndUnsupportedTypesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> DriverType.named(null));
        assertThrows(IllegalArgumentException.class, () -> DriverType.named("Unknown"));
        assertThrows(IllegalArgumentException.class, () -> OrderType.named(null));
        assertThrows(IllegalArgumentException.class, () -> PricingStrategy.named(null));
        assertThrows(IllegalArgumentException.class, () -> PricingStrategy.deliveryFee(null));
        OrderService service = new OrderService();
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1, Collections.singletonMap(1,1),
                "Main Street 12", "Hebron", "Normal Pricing", (OrderType) null));
    }

    @Test
    void driversRejectInvalidDistancesAndLoads() {
        DriverType driver = DriverType.named("Car");
        assertFalse(driver.canDeliver(null, 1, null, BigDecimal.ONE));
        assertFalse(driver.canDeliver(new BigDecimal("-1"), 1, null, BigDecimal.ONE));
        assertFalse(driver.canDeliver(BigDecimal.ONE, 0, null, BigDecimal.ONE));
        assertFalse(driver.canDeliver(BigDecimal.ONE, 51, null, BigDecimal.ONE));
        assertFalse(DriverType.named("ElectricVehicle").canDeliver(BigDecimal.ONE, 1, BigDecimal.TEN, null));
    }

    @Test
    void distanceMustBePresentAndWithinRange() {
        DeliveryService delivery = new DeliveryService();
        assertThrows(IllegalArgumentException.class, () -> delivery.setDistance(manager, 1, null));
        assertThrows(IllegalArgumentException.class, () -> delivery.setDistance(manager, 1, new BigDecimal("1000000")));
        assertThrows(IllegalArgumentException.class, () -> delivery.setDistance(customer, 1, BigDecimal.ONE));
    }

    @Test
    void fastestDriverStrategyRejectsZeroAndNegativeSpeeds() {
        DriverAssignmentStrategy strategy = DriverAssignmentStrategy.named("Fastest Driver");
        assertEquals(Double.POSITIVE_INFINITY, strategy.score(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO));
        assertEquals(Double.POSITIVE_INFINITY, strategy.score(BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ONE.negate()));
    }
}
