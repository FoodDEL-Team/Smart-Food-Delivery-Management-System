import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class PricingStrategyTest {
    @Test
    void normalPricingAddsDeliveryFee() {
        BigDecimal total = PricingStrategy.named("Normal Pricing").calculate(new BigDecimal("20.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("30.00"), total);
    }

    @Test
    void peakHoursIncreaseDeliveryFee() {
        BigDecimal total = PricingStrategy.named("Peak-Hour Pricing").calculate(new BigDecimal("20.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("32.00"), total);
    }

    @Test
    void expressPricingAddsExtraFee() {
        BigDecimal total = PricingStrategy.named("Express Delivery Pricing").calculate(new BigDecimal("20.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("35.00"), total);
    }

    @Test
    void promotionalPricingAppliesDiscount() {
        BigDecimal total = PricingStrategy.named("Promotional Pricing").calculate(new BigDecimal("20.00"), new BigDecimal("5.00"));
        assertEquals(new BigDecimal("27.00"), total);
    }

    @Test
    void expressOrderAddsItsFeeToNormalPricing() {
        BigDecimal total = PricingStrategy.named("Normal Pricing").calculate(
                new BigDecimal("20.00"), new BigDecimal("5.00"), OrderType.named("Express").additionalDeliveryFee());
        assertEquals(new BigDecimal("35.00"), total);
    }

    @Test
    void negativeDistanceIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PricingStrategy.deliveryFee(new BigDecimal("-1")));
    }

    @Test
    void unknownPricingIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> PricingStrategy.named("Unknown"));
    }
}
