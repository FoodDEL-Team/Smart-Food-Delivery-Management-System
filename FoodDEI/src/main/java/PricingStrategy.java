import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Provides named normal, peak, express and promotional pricing implementations and shared delivery charge, discount and rounding helpers.
 *
 * <p>Example usage:</p>
 * <pre>{@code
 * java.math.BigDecimal bill = PricingStrategy.named("Normal Pricing")
 *     .calculate(new java.math.BigDecimal("20"), new java.math.BigDecimal("5"));
 * // bill is 30.00
 * }</pre>
 *
 * @since 0.0.1-SNAPSHOT
 */
public interface PricingStrategy {
    String NORMAL = "Normal Pricing";
    String PEAK_HOUR = "Peak-Hour Pricing";
    String EXPRESS_DELIVERY = "Express Delivery Pricing";
    String PROMOTIONAL = "Promotional Pricing";

    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    String getName();
    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param foodSubtotal food item subtotal before delivery charges
     * @param distanceKm restaurant to customer distance in kilometres
     * @return the rounded final bill
     */
    BigDecimal calculate(BigDecimal foodSubtotal, BigDecimal distanceKm);

    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param foodSubtotal food item subtotal before delivery charges
     * @param distanceKm restaurant to customer distance in kilometres
     * @param additionalDeliveryFee order type surcharge added to the delivery charge
     * @return the rounded final bill
     */
    default BigDecimal calculate(BigDecimal foodSubtotal, BigDecimal distanceKm, BigDecimal additionalDeliveryFee) {
        BigDecimal fee = PricingStrategy.deliveryCharge(getName(), distanceKm).add(additionalDeliveryFee);
        BigDecimal reduction = PricingStrategy.discount(getName(), foodSubtotal, fee);
        return foodSubtotal.add(fee).subtract(reduction).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Selects a supported concrete policy by its exact stored name.
     *
     * @param name exact supported policy or type name
     * @return a concrete implementation for the supplied name
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    static PricingStrategy named(String name) {
        switch (name == null ? "" : name) {
            case NORMAL: return new NormalPricing();
            case PEAK_HOUR: return new PeakHourPricing();
            case EXPRESS_DELIVERY: return new ExpressDeliveryPricing();
            case PROMOTIONAL: return new PromotionalPricing();
            default: throw new IllegalArgumentException("Select a pricing strategy.");
        }
    }

    /**
     * Calculates the base delivery charge at 2.00 per kilometre, rounded to two decimal places.
     *
     * @param distanceKm restaurant to customer distance in kilometres
     * @return the rounded base delivery fee
     */
    static BigDecimal deliveryFee(BigDecimal distanceKm) {
        if (distanceKm == null || distanceKm.signum() < 0)
            throw new IllegalArgumentException("Enter a valid delivery distance.");
        return distanceKm.multiply(new BigDecimal("2.00")).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Applies the peak multiplier or express pricing surcharge to the distance based delivery fee.
     *
     * @param name display name or supported policy name, as required by this operation
     * @param distanceKm restaurant to customer distance in kilometres
     * @return the strategy adjusted delivery fee before any order type surcharge
     */
    static BigDecimal deliveryCharge(String name, BigDecimal distanceKm) {
        BigDecimal DeliveryFee = deliveryFee(distanceKm);
        // BigDecimal peakFee = DeliveryFee.multiply(new BigDecimal("1.20"));
        // return peakFee;
        if (PEAK_HOUR.equals(name)) return DeliveryFee.multiply(new BigDecimal("1.20")).setScale(2, RoundingMode.HALF_UP);
        if (EXPRESS_DELIVERY.equals(name)) return DeliveryFee.add(new BigDecimal("5.00"));
        return DeliveryFee;
    }

    /**
     * Calculates the ten percent promotional discount; other pricing names receive a zero discount.
     *
     * @param name display name or supported policy name, as required by this operation
     * @param subtotal food subtotal before delivery charges
     * @param deliveryCharge delivery charge used when computing a discount
     * @return the rounded promotional reduction or zero
     */
    static BigDecimal discount(String name, BigDecimal subtotal, BigDecimal deliveryCharge) {
        if (!PROMOTIONAL.equals(name)) return BigDecimal.ZERO.setScale(2);
        return subtotal.add(deliveryCharge).multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Combines the food subtotal, multiplied distance fee, express surcharge and fractional discount into a rounded final bill.
     *
     * @param foodSubtotal food item subtotal before delivery charges
     * @param distanceKm restaurant to customer distance in kilometres
     * @param multiplier delivery fee multiplier for the selected pricing policy
     * @param expressFee extra express pricing surcharge
     * @param discount fractional discount applied to the amount before discount
     * @return the rounded discounted final bill
     */
    static BigDecimal total(BigDecimal foodSubtotal, BigDecimal distanceKm, BigDecimal multiplier,
                            BigDecimal expressFee, BigDecimal discount) {
        BigDecimal fee = deliveryFee(distanceKm).multiply(multiplier).setScale(2, RoundingMode.HALF_UP)
                .add(expressFee);
        BigDecimal beforeDiscount = foodSubtotal.add(fee);
        BigDecimal reduction = beforeDiscount.multiply(discount).setScale(2, RoundingMode.HALF_UP);
        return beforeDiscount.subtract(reduction).setScale(2, RoundingMode.HALF_UP);
    }
}

/**
 * Adds the distance based delivery fee to the food subtotal without a surcharge multiplier or promotional discount.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class NormalPricing implements PricingStrategy {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return NORMAL; }
    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param subtotal food subtotal before delivery charges
     * @param distance delivery distance in kilometres for delivery operations or pricing calculations
     * @return the rounded final bill
     */
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}

/**
 * Increases the distance based delivery fee by twenty percent before adding it to the food subtotal.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class PeakHourPricing implements PricingStrategy {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return PEAK_HOUR; }
    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param subtotal food subtotal before delivery charges
     * @param distance delivery distance in kilometres for delivery operations or pricing calculations
     * @return the rounded final bill
     */
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, new BigDecimal("1.20"), BigDecimal.ZERO, BigDecimal.ZERO);
    }
}

/**
 * Adds a 5.00 pricing surcharge to the distance based delivery fee, independently of any Express order type surcharge.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class ExpressDeliveryPricing implements PricingStrategy {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return EXPRESS_DELIVERY; }
    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param subtotal food subtotal before delivery charges
     * @param distance delivery distance in kilometres for delivery operations or pricing calculations
     * @return the rounded final bill
     */
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, new BigDecimal("5.00"), BigDecimal.ZERO);
    }
}

/**
 * Applies a ten percent discount to the food subtotal plus delivery charge.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class PromotionalPricing implements PricingStrategy {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return PROMOTIONAL; }
    /**
     * Calculates the final food and delivery bill using this pricing policy and rounds monetary results to two decimal places.
     *
     * @param subtotal food subtotal before delivery charges
     * @param distance delivery distance in kilometres for delivery operations or pricing calculations
     * @return the rounded final bill
     */
    public BigDecimal calculate(BigDecimal subtotal, BigDecimal distance) {
        return PricingStrategy.total(subtotal, distance, BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("0.10"));
    }
}
