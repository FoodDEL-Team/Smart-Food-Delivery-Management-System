import java.math.BigDecimal;

/** A named order type; concrete types let the order workflow treat types polymorphically. */
public abstract class OrderType {
    public abstract String getName();
    public abstract BigDecimal additionalDeliveryFee();
    public abstract boolean requiresScheduledTime();

    public static OrderType named(String name) {
        if (name == null) throw new IllegalArgumentException("Select an order type.");
        switch (name) {
            case "Standard": return new StandardOrder();
            case "Express": return new ExpressOrder();
            case "Scheduled": return new ScheduledOrder();
            default: throw new IllegalArgumentException("Select a supported order type.");
        }
    }

    public static OrderType standard() { return new StandardOrder(); }
}

final class StandardOrder extends OrderType {
    public String getName() { return "Standard"; }
    public BigDecimal additionalDeliveryFee() { return BigDecimal.ZERO.setScale(2); }
    public boolean requiresScheduledTime() { return false; }
}

final class ExpressOrder extends OrderType {
    private static final BigDecimal ADDITIONAL_DELIVERY_FEE = new BigDecimal("5.00");
    public String getName() { return "Express"; }
    public BigDecimal additionalDeliveryFee() { return ADDITIONAL_DELIVERY_FEE; }
    public boolean requiresScheduledTime() { return false; }
}

final class ScheduledOrder extends OrderType {
    public String getName() { return "Scheduled"; }
    public BigDecimal additionalDeliveryFee() { return BigDecimal.ZERO.setScale(2); }
    public boolean requiresScheduledTime() { return true; }
}
