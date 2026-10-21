# Sprint 2: Order Operations

Customers can add available menu items to a single-restaurant cart, remove items,
enter a delivery address and area, and place an order. **My Orders** shows current
orders and lets the customer cancel their own Pending orders. Refresh reloads statuses.

The service rereads restaurant policies, availability and prices inside a PostgreSQL
transaction. Shared row locks prevent catalog edits during checkout. Totals use
BigDecimal; order items retain the price at checkout. Orders and status history
commit together. Cancellation uses an ownership/status conditional update, so a
stale screen cannot cancel an order that has already entered preparation.

## Policy assumptions

- Delivery area matches the restaurant's `delivery_zone` after trimming, collapsing
  whitespace and ignoring letter case. Each restaurant currently has one area.
- Address validation requires 5–255 characters, at least one letter, and no control
  characters. It checks format; it does not verify a physical address with a map service.
- The minimum applies to the item subtotal; equality is accepted. Standard orders
  use the schema's default zero delivery fee. No new fees or payments are introduced.
- Only Pending orders can be cancelled. Confirmed and all later statuses are rejected.

Uses existing `restaurants`, `menu_items`, `orders`, `order_items` and
`order_status_history` tables from the project schema. No database migration is needed
when those tables match that schema. Existing data is preserved.

## Integration verification (PowerShell)

Requires a JDK and PostgreSQL configured through the existing `DBConnection`.
The database account must be able to create a schema. The test creates a uniquely
named schema, inserts fixtures there, and drops only that schema in `finally`.
It never inserts test orders into application tables.

```powershell
$taskCp = "$env:USERPROFILE/.m2/repository/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar;$env:USERPROFILE/.m2/repository/org/mindrot/jbcrypt/0.4/jbcrypt-0.4.jar"
New-Item -ItemType Directory -Force target/sprint2-check | Out-Null
javac --release 8 -cp $taskCp -d target/sprint2-check src/main/java/*.java src/test/java/OrderServiceIntegrationTest.java
if ($LASTEXITCODE -eq 0) {
    java -cp "target/sprint2-check;$taskCp" OrderServiceIntegrationTest
}
```

The suite covers valid placement, exact decimal totals and minimum boundaries,
empty/invalid orders, unavailable/missing/foreign items, closed restaurants, delivery
area/address rejection, private order lists, cancellation status/ownership rules,
and rollback after order-item or status-history insertion failures.
