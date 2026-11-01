import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class OrderTypeTest {
    @Test
    void standardOrderHasNoExtraFee() {
        OrderType type = OrderType.named("Standard");
        assertEquals(new BigDecimal("0.00"), type.additionalDeliveryFee());
        assertFalse(type.requiresScheduledTime());
    }

    @Test
    void expressOrderHasExtraFee() {
        assertEquals(new BigDecimal("5.00"), OrderType.named("Express").additionalDeliveryFee());
    }

    @Test
    void scheduledOrderRequiresDeliveryTime() {
        assertTrue(OrderType.named("Scheduled").requiresScheduledTime());
    }

    @Test
    void unknownOrderTypeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> OrderType.named("Unknown"));
    }
}
