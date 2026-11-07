import java.math.BigDecimal;

/** Chooses how eligible drivers are ranked for an order. */
/**
 * Defines how eligible available drivers are ranked. Lower scores are preferred; eligibility is checked by DeliveryService before ranking.
 *
 * @since 0.0.1-SNAPSHOT
 */
public interface DriverAssignmentStrategy {
    /**
     * Returns the ranking score for an eligible driver; lower values are preferred.
     *
     * @param distanceToRestaurant driver approach distance to the restaurant in kilometres
     * @param orderDistance restaurant to customer delivery distance in kilometres
     * @param averageSpeed average driver speed in kilometres per hour
     * @return the ranking score, or positive infinity for unusable speed in Fastest Driver
     */
    double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed);

    /**
     * Selects a supported concrete policy by its exact stored name.
     *
     * @param name exact supported driver assignment strategy name
     * @return a concrete implementation for the supplied name
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    static DriverAssignmentStrategy named(String name) {
        if ("Nearest Driver".equals(name)) return new NearestDriverStrategy();
        if ("Fastest Driver".equals(name)) return new FastestDriverStrategy();
        throw new IllegalArgumentException("Select a driver strategy.");
    }
}

/**
 * Ranks drivers by their stored distance to the order's restaurant, preferring the smallest distance.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class NearestDriverStrategy implements DriverAssignmentStrategy {
    /**
     * Ranks a driver using the approach distance; lower values are preferred.
     *
     * @param distanceToRestaurant driver approach distance to the restaurant in kilometres
     * @param orderDistance restaurant to customer delivery distance in kilometres
     * @param averageSpeed average driver speed in kilometres per hour
     * @return the ranking score, or positive infinity for unusable speed in Fastest Driver
     */
    public double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed) {
        return distanceToRestaurant.doubleValue();
    }
}

/**
 * Ranks drivers by estimated trip time: approach distance plus delivery distance divided by average speed. Missing or nonpositive speed is ineligible for this ranking.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class FastestDriverStrategy implements DriverAssignmentStrategy {
    /**
     * Ranks a driver using approach plus delivery distance divided by speed; invalid speed gives positive infinity.
     *
     * @param distanceToRestaurant driver approach distance to the restaurant in kilometres
     * @param orderDistance restaurant to customer delivery distance in kilometres
     * @param averageSpeed average driver speed in kilometres per hour
     * @return the ranking score, or positive infinity for unusable speed in Fastest Driver
     */
    public double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed) {
        if (averageSpeed == null || averageSpeed.signum() <= 0) return Double.POSITIVE_INFINITY;
        return distanceToRestaurant.add(orderDistance).doubleValue() / averageSpeed.doubleValue();
    }
}
