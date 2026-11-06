import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class OrderTimeTest {
    @Test
    void scheduledOrdersMustBeAfterTheMockedCurrentTime() throws Exception {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(Instant.parse("2030-01-01T12:00:00Z"));
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        OrderService service = new OrderService(() -> { throw new AssertionError("Database should not be opened"); },
                mock(NotificationService.class), clock);
        User customer = new User(1, "Customer", "customer@test", "Customer");
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1,
                Collections.singletonMap(1, 1), "Main Street 12", "Hebron", "Normal Pricing", "Scheduled",
                java.time.LocalDateTime.of(2030, 1, 1, 12, 0)));
        assertThrows(IllegalArgumentException.class, () -> service.placeOrder(customer, 1,
                Collections.singletonMap(1, 1), "Main Street 12", "Hebron", "Normal Pricing", "Scheduled",
                java.time.LocalDateTime.of(2030, 1, 1, 11, 59)));
        verify(clock, atLeastOnce()).instant();
    }
}
