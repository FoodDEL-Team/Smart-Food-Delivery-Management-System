import java.math.BigDecimal;

/** A named order type; concrete types let the order workflow treat types polymorphically. */
/**
 * Defines the order name, additional delivery surcharge and requirement for a scheduled delivery timestamp.
 *
 * @since 0.0.1-SNAPSHOT
 */
public abstract class OrderType {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public abstract String getName();
    /**
     * Returns the delivery surcharge contributed by this order type.
     *
     * @return the order type surcharge
     */
    public abstract BigDecimal additionalDeliveryFee();
    /**
     * Indicates whether the order type requires a future delivery timestamp at placement.
     *
     * @return true for Scheduled orders; false otherwise
     */
    public abstract boolean requiresScheduledTime();

    /**
     * Selects a supported concrete policy by its exact stored name.
     *
     * @param name exact supported policy or type name
     * @return a concrete implementation for the supplied name
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    public static OrderType named(String name) {
        if (name == null) throw new IllegalArgumentException("Select an order type.");
        switch (name) {
            case "Standard": return new StandardOrder();
            case "Express": return new ExpressOrder();
            case "Scheduled": return new ScheduledOrder();
            default: throw new IllegalArgumentException("Select a supported order type.");
        }
    }

    /**
     * Creates the Standard order policy.
     *
     * @return a Standard order policy
     */
    public static OrderType standard() { return new StandardOrder(); }
}

/**
 * Represents an order with no type surcharge and no scheduled delivery time requirement.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class StandardOrder extends OrderType {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Standard"; }
    /**
     * Returns the delivery surcharge contributed by this order type.
     *
     * @return the order type surcharge
     */
    public BigDecimal additionalDeliveryFee() { return BigDecimal.ZERO.setScale(2); }
    /**
     * Indicates whether the order type requires a future delivery timestamp at placement.
     *
     * @return true for Scheduled orders; false otherwise
     */
    public boolean requiresScheduledTime() { return false; }
}

/**
 * Represents an order with an additional delivery surcharge of 5.00, independent of the selected pricing strategy.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class ExpressOrder extends OrderType {
    /**
     * Additional Express order type delivery surcharge of 5.00.
     */
    private static final BigDecimal ADDITIONAL_DELIVERY_FEE = new BigDecimal("5.00");
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Express"; }
    /**
     * Returns the delivery surcharge contributed by this order type.
     *
     * @return the order type surcharge
     */
    public BigDecimal additionalDeliveryFee() { return ADDITIONAL_DELIVERY_FEE; }
    /**
     * Indicates whether the order type requires a future delivery timestamp at placement.
     *
     * @return true for Scheduled orders; false otherwise
     */
    public boolean requiresScheduledTime() { return false; }
}

/**
 * Represents an order requiring a future delivery timestamp at placement. The type adds no surcharge and does not itself schedule automatic dispatch.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class ScheduledOrder extends OrderType {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Scheduled"; }
    /**
     * Returns the delivery surcharge contributed by this order type.
     *
     * @return the order type surcharge
     */
    public BigDecimal additionalDeliveryFee() { return BigDecimal.ZERO.setScale(2); }
    /**
     * Indicates whether the order type requires a future delivery timestamp at placement.
     *
     * @return true for Scheduled orders; false otherwise
     */
    public boolean requiresScheduledTime() { return true; }
}
