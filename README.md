# Smart Food Delivery Management System

A Java and PostgreSQL project for managing food delivery orders. The database schema models customers and managers, restaurants, menu items, drivers, orders, payments, status history, and notifications.

## Requirements

- Java Development Kit (JDK) 26, as specified in `FoodDEl/pom.xml`.
- Apache Maven.
- PostgreSQL and pgAdmin (included in the Windows installer).

Download PostgreSQL from the [official PostgreSQL downloads page](https://www.postgresql.org/download/). On Windows, choose **Windows** and use the interactive installer.

## Set up the database

1. Start PostgreSQL and create a database for the project (for example, `Food Del`).
2. Open that database in pgAdmin and choose **Tools → Query Tool**.
3. Open the repository's `food del schema.sql`, execute the entire script, then refresh the database's **Schemas → public → Tables** list.

The schema script drops existing project tables before recreating them. Use it only with a new or disposable project database; running it again deletes existing project data.

## Configure the database connection

Before connecting the Java application to PostgreSQL, open `DBConnection.java` and update the connection URL, database username, and password to match your PostgreSQL installation. In the current source tree, `DBConnection.java` is not present yet, so add or locate that class before configuring the Java database connection.

Typical PostgreSQL settings look like:

```java
String url = "jdbc:postgresql://localhost:5432/Food%20Del";
String user = "postgres";
String password = "your_postgres_password";
```

Keep your actual password private; do not commit it to a public repository.

## Build and run

The Maven project is in `FoodDEl/`. From the repository root, build it with:

```powershell
mvn -f FoodDEl/pom.xml clean package
```

The current Java entry point is `com.barbershop.fooddel.FoodDEl`. Run it from the `FoodDEl` folder with:

```powershell
mvn exec:java -Dexec.mainClass=com.barbershop.fooddel.FoodDEl
```

The current entry point is a starter scaffold; the SQL schema defines the database structure, but the user-facing application workflows and database connection class still need to be implemented in this source tree.
