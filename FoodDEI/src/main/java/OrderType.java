/** A named order type; concrete types let the order workflow treat types polymorphically. */
public abstract class OrderType {
    public abstract String getName();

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
}

final class ExpressOrder extends OrderType {
    public String getName() { return "Express"; }
}

final class ScheduledOrder extends OrderType {
    public String getName() { return "Scheduled"; }
}
