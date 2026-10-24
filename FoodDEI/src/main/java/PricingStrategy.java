import java.math.BigDecimal;
import java.math.RoundingMode;

public interface PricingStrategy {
    String getName();
    BigDecimal calculate(BigDecimal foodSubtotal, BigDecimal distanceKm);

    default BigDecimal calculate(BigDecimal foodSubtotal, BigDecimal distanceKm, BigDecimal additionalDeliveryFee) {
        BigDecimal fee = PricingStrategy.deliveryCharge(getName(), distanceKm).add(additionalDeliveryFee);
        BigDecimal reduction = PricingStrategy.discount(getName(), foodSubtotal, fee);
        return foodSubtotal.add(fee).subtract(reduction).setScale(2, RoundingMode.HALF_UP);
    }

    static PricingStrategy named(String name) {
        switch (name == null ? "" : name) {
            case "Normal Pricing": return new NormalPricing();
            case "Peak-Hour Pricing": return new PeakHourPricing();
            case "Express Delivery Pricing": return new ExpressDeliveryPricing();
            case "Promotional Pricing": return new PromotionalPricing();
            default: throw new IllegalArgumentException("Select a pricing strategy.");
        }
    }

    static BigDecimal deliveryFee(BigDecimal distanceKm) {
        if (distanceKm == null || distanceKm.signum() < 0)
            throw new IllegalArgumentException("Enter a valid delivery distance.");
        return distanceKm.multiply(new BigDecimal("2.00")).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal deliveryCharge(String name, BigDecimal distanceKm) {
        BigDecimal fee = deliveryFee(distanceKm);
        if ("Peak-Hour Pricing".equals(name)) return fee.multiply(new BigDecimal("1.20")).setScale(2, RoundingMode.HALF_UP);
        if ("Express Delivery Pricing".equals(name)) return fee.add(new BigDecimal("5.00"));
        return fee;
    }

    static BigDecimal discount(String name, BigDecimal subtotal, BigDecimal deliveryCharge) {
        if (!"Promotional Pricing".equals(name)) return BigDecimal.ZERO.setScale(2);
        return subtotal.add(deliveryCharge).multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal total(BigDecimal foodSubtotal, BigDecimal distanceKm, BigDecimal multiplier,
                            BigDecimal expressFee, BigDecimal discount) {
        BigDecimal fee = deliveryFee(distanceKm).multiply(multiplier).setScale(2, RoundingMode.HALF_UP)
                .add(expressFee);
        BigDecimal beforeDiscount = foodSubtotal.add(fee);
        BigDecimal reduction = beforeDiscount.multiply(discount).setScale(2, RoundingMode.HALF_UP);
        return beforeDiscount.subtract(reduction).setScale(2, RoundingMode.HALF_UP);
    }
}

final class NormalPricing implements PricingStrategy {
    public String getName() { return "Normal Pricing"; }
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}

final class PeakHourPricing implements PricingStrategy {
    public String getName() { return "Peak-Hour Pricing"; }
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, new BigDecimal("1.20"), BigDecimal.ZERO, BigDecimal.ZERO);
    }
}

final class ExpressDeliveryPricing implements PricingStrategy {
    public String getName() { return "Express Delivery Pricing"; }
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, new BigDecimal("5.00"), BigDecimal.ZERO);
    }
}

final class PromotionalPricing implements PricingStrategy {
    public String getName() { return "Promotional Pricing"; }
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("0.10"));
    }
}
