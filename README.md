# Smart Food Delivery Management System

FoodDEI is a Java Swing desktop application for managing restaurant orders and deliveries. Customers browse menus, place orders, and track their status. Restaurant managers manage menus, prepare orders, assign drivers, and record cash payments. Drivers view their assigned orders and update delivery status.

## PostgreSQL setup

1. Start PostgreSQL and create an empty database named `fooddei`. Use pgAdmin or run `CREATE DATABASE fooddei;` from a connection to an existing database such as `postgres`.
2. Open the new `fooddei` database in pgAdmin and run [`food del schema.sql`](food%20del%20schema.sql) in the Query Tool. You can also run the following `psql` command from the repository root.

   ```sh
   psql -h localhost -p 5432 -U postgres -d fooddei -v ON_ERROR_STOP=1 -f "food del schema.sql"
   ```

3. Create `FoodDEI/.database.properties` with the following settings. Replace the password placeholder with the password for your PostgreSQL user, and adjust the host, port, or user if needed.

   ```properties
   FOODDEI_DB_URL=jdbc:postgresql://localhost:5432/fooddei
   FOODDEI_DB_USER=postgres
   FOODDEI_DB_PASSWORD=your_postgresql_password
   ```

[`DBConnection.java`](FoodDEI/src/main/java/DBConnection.java) uses these settings to open JDBC connections through the PostgreSQL driver declared in [`pom.xml`](FoodDEI/pom.xml). The local settings file is ignored by Git. You can also set the same three values as environment variables. If any of these variables is set, the app skips the local file, so set all three when using that method.

## Run the app

Import `FoodDEI` as a Maven project in your IDE and run [`Main.java`](FoodDEI/src/main/java/Main.java). Use `FoodDEI` or the repository root as the working directory so the app can find the local settings file. With a fresh database, use **Sign Up** to create an account. Create a manager account and add a restaurant and menu before testing the customer ordering flow.
