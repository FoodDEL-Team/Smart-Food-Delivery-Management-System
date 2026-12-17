import java.math.BigDecimal;

/**
 * Defines polymorphic vehicle distance, capacity and available range rules. Eligibility counts item quantities rather than weight or volume.
 *
 * @since 0.0.1-SNAPSHOT
 */
public abstract class DriverType {
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public abstract String getName();
    /**
     * Returns the fixed type delivery distance limit, or null when the type has no fixed limit.
     *
     * @return the maximum delivery distance in kilometres, or null for no fixed type limit
     */
    public abstract BigDecimal maximumDeliveryDistanceKm();
    /**
     * Returns the maximum sum of item quantities permitted for this vehicle type.
     *
     * @return the type capacity in item units
     */
    public abstract int maximumOrderUnits();
    /**
     * Indicates whether approach plus delivery distance must fit the recorded available vehicle range.
     *
     * @return true when available vehicle range is mandatory
     */
    public abstract boolean requiresAvailableRange();

    /**
     * Checks positive order load, type capacity, delivery distance and applicable profile range limits.
     *
     * @param deliveryDistanceKm restaurant to customer delivery distance in kilometres
     * @param orderUnits sum of item quantities in the order
     * @param availableRangeKm recorded remaining vehicle range, or optional profile distance limit
     * @param distanceToRestaurantKm driver approach distance in kilometres
     * @return true when the supplied route and load satisfy the vehicle rules
     */
    public final boolean canDeliver(BigDecimal deliveryDistanceKm, int orderUnits,
                                    BigDecimal availableRangeKm, BigDecimal distanceToRestaurantKm) {
        if (deliveryDistanceKm == null || deliveryDistanceKm.signum() < 0 || orderUnits <= 0
                || orderUnits > maximumOrderUnits()) return false;
        BigDecimal typeLimit = maximumDeliveryDistanceKm();
        if (typeLimit != null) {
            if (deliveryDistanceKm.compareTo(typeLimit) > 0) {
                return false;
            }
        }
        if (requiresAvailableRange()) {
            return availableRangeKm != null && distanceToRestaurantKm != null
                    && distanceToRestaurantKm.add(deliveryDistanceKm).compareTo(availableRangeKm) <= 0;
        }
        if (availableRangeKm == null || deliveryDistanceKm.compareTo(availableRangeKm) <= 0) {
            return true;
        } else {
            return false;
        }
    }

    /**
     * Selects a supported concrete policy by its exact stored name.
     *
     * @param name exact supported policy or type name
     * @return a concrete implementation for the supplied name
     * @throws IllegalArgumentException if the supplied value or caller does not satisfy this operation's validation rules
     */
    public static DriverType named(String name) {
        if (name == null) throw new IllegalArgumentException("Select a driver type.");
        switch (name) {
            case "Bicycle": return new BicycleDriver();
            case "Motorcycle": return new MotorcycleDriver();
            case "Car": return new CarDriver();
            case "ElectricVehicle": return new ElectricVehicleDriver();
            default: throw new IllegalArgumentException("Select a supported driver type.");
        }
    }

    /**
     * Creates the supported driver type choices for vehicle selectors.
     *
     * @return the supported driver type choices
     */
    public static DriverType[] options() {
        return new DriverType[] {
            new BicycleDriver(), new MotorcycleDriver(), new CarDriver(), new ElectricVehicleDriver()
        };
    }

    /**
     * Returns the display name used by Swing list and selector controls.
     *
     * @return the display name
     */
    @Override public final String toString() { return getName(); }
}

/**
 * Limits deliveries to 10 kilometres and orders to five item units, subject to an optional profile distance limit.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class BicycleDriver extends DriverType {
    /**
     * Type specific maximum delivery distance in kilometres; null means no fixed type cap.
     */
    private static final BigDecimal maxDeliveryDistanceKm = new BigDecimal("10.00");
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Bicycle"; }
    /**
     * Returns the fixed type delivery distance limit, or null when the type has no fixed limit.
     *
     * @return the maximum delivery distance in kilometres, or null for no fixed type limit
     */
    public BigDecimal maximumDeliveryDistanceKm() { return maxDeliveryDistanceKm; }
    /**
     * Returns the maximum sum of item quantities permitted for this vehicle type.
     *
     * @return the type capacity in item units
     */
    public int maximumOrderUnits() { return 5; }
    /**
     * Indicates whether approach plus delivery distance must fit the recorded available vehicle range.
     *
     * @return true when available vehicle range is mandatory
     */
    public boolean requiresAvailableRange() { return false; }
}

/**
 * Limits deliveries to 30 kilometres and orders to fifteen item units, subject to an optional profile distance limit.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class MotorcycleDriver extends DriverType {
    /**
     * Type specific maximum delivery distance in kilometres; null means no fixed type cap.
     */
    private static final BigDecimal maxDeliveryDistanceKm = new BigDecimal("30.00");
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Motorcycle"; }
    /**
     * Returns the fixed type delivery distance limit, or null when the type has no fixed limit.
     *
     * @return the maximum delivery distance in kilometres, or null for no fixed type limit
     */
    public BigDecimal maximumDeliveryDistanceKm() { return maxDeliveryDistanceKm; }
    /**
     * Returns the maximum sum of item quantities permitted for this vehicle type.
     *
     * @return the type capacity in item units
     */
    public int maximumOrderUnits() { return 15; }
    /**
     * Indicates whether approach plus delivery distance must fit the recorded available vehicle range.
     *
     * @return true when available vehicle range is mandatory
     */
    public boolean requiresAvailableRange() { return false; }
}

/**
 * Supports up to fifty item units without a fixed type distance limit. An optional profile distance limit still applies.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class CarDriver extends DriverType {
    /**
     * Type specific maximum delivery distance in kilometres; null means no fixed type cap.
     */
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = null;
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "Car"; }
    /**
     * Returns the fixed type delivery distance limit, or null when the type has no fixed limit.
     *
     * @return the maximum delivery distance in kilometres, or null for no fixed type limit
     */
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    /**
     * Returns the maximum sum of item quantities permitted for this vehicle type.
     *
     * @return the type capacity in item units
     */
    public int maximumOrderUnits() { return 50; }
    /**
     * Indicates whether approach plus delivery distance must fit the recorded available vehicle range.
     *
     * @return true when available vehicle range is mandatory
     */
    public boolean requiresAvailableRange() { return false; }
}

/**
 * Supports up to fifty item units and requires recorded available range sufficient for the restaurant approach and delivery route.
 *
 * @since 0.0.1-SNAPSHOT
 */
final class ElectricVehicleDriver extends DriverType {
    /**
     * Type specific maximum delivery distance in kilometres; null means no fixed type cap.
     */
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = null;
    /**
     * Returns the persisted name identifying this policy or type.
     *
     * @return the stored name
     */
    public String getName() { return "ElectricVehicle"; }
    /**
     * Returns the fixed type delivery distance limit, or null when the type has no fixed limit.
     *
     * @return the maximum delivery distance in kilometres, or null for no fixed type limit
     */
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    /**
     * Returns the maximum sum of item quantities permitted for this vehicle type.
     *
     * @return the type capacity in item units
     */
    public int maximumOrderUnits() { return 50; }
    /**
     * Indicates whether approach plus delivery distance must fit the recorded available vehicle range.
     *
     * @return true when available vehicle range is mandatory
     */
    public boolean requiresAvailableRange() { return true; }
}
