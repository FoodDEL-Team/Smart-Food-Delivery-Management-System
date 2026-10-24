import java.math.BigDecimal;

/** A driver vehicle type stored with each driver profile. */
public abstract class DriverType {
    public abstract String getName();
    public abstract BigDecimal maximumDeliveryDistanceKm();
    public abstract int maximumOrderUnits();
    public abstract boolean requiresAvailableRange();

    public final boolean canDeliver(BigDecimal deliveryDistanceKm, int orderUnits,
                                    BigDecimal availableRangeKm, BigDecimal distanceToRestaurantKm) {
        if (deliveryDistanceKm == null || deliveryDistanceKm.signum() < 0 || orderUnits <= 0
                || orderUnits > maximumOrderUnits()) return false;
        BigDecimal typeLimit = maximumDeliveryDistanceKm();
        if (typeLimit != null && deliveryDistanceKm.compareTo(typeLimit) > 0) return false;
        if (requiresAvailableRange()) {
            return availableRangeKm != null && distanceToRestaurantKm != null
                    && distanceToRestaurantKm.add(deliveryDistanceKm).compareTo(availableRangeKm) <= 0;
        }
        return availableRangeKm == null || deliveryDistanceKm.compareTo(availableRangeKm) <= 0;
    }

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

    public static DriverType[] options() {
        return new DriverType[] {
            new BicycleDriver(), new MotorcycleDriver(), new CarDriver(), new ElectricVehicleDriver()
        };
    }

    @Override public final String toString() { return getName(); }
}

final class BicycleDriver extends DriverType {
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = new BigDecimal("10.00");
    public String getName() { return "Bicycle"; }
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    public int maximumOrderUnits() { return 5; }
    public boolean requiresAvailableRange() { return false; }
}

final class MotorcycleDriver extends DriverType {
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = new BigDecimal("30.00");
    public String getName() { return "Motorcycle"; }
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    public int maximumOrderUnits() { return 15; }
    public boolean requiresAvailableRange() { return false; }
}

final class CarDriver extends DriverType {
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = null;
    public String getName() { return "Car"; }
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    public int maximumOrderUnits() { return 50; }
    public boolean requiresAvailableRange() { return false; }
}

final class ElectricVehicleDriver extends DriverType {
    private static final BigDecimal MAX_DELIVERY_DISTANCE_KM = null;
    public String getName() { return "ElectricVehicle"; }
    public BigDecimal maximumDeliveryDistanceKm() { return MAX_DELIVERY_DISTANCE_KM; }
    public int maximumOrderUnits() { return 50; }
    public boolean requiresAvailableRange() { return true; }
}
