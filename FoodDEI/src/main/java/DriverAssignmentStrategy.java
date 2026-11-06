import java.math.BigDecimal;

/** Chooses how eligible drivers are ranked for an order. */
public interface DriverAssignmentStrategy {
    double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed);

    static DriverAssignmentStrategy named(String name) {
        if ("Nearest Driver".equals(name)) return new NearestDriverStrategy();
        if ("Fastest Driver".equals(name)) return new FastestDriverStrategy();
        throw new IllegalArgumentException("Select a driver strategy.");
    }
}

final class NearestDriverStrategy implements DriverAssignmentStrategy {
    public double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed) {
        return distanceToRestaurant.doubleValue();
    }
}

final class FastestDriverStrategy implements DriverAssignmentStrategy {
    public double score(BigDecimal distanceToRestaurant, BigDecimal orderDistance, BigDecimal averageSpeed) {
        if (averageSpeed == null || averageSpeed.signum() <= 0) return Double.POSITIVE_INFINITY;
        return distanceToRestaurant.add(orderDistance).doubleValue() / averageSpeed.doubleValue();
    }
}
