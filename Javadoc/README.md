# Smart Food Delivery Management System

A Java Swing and PostgreSQL application for customer, restaurant manager, and driver workflows. The Maven project is in `FoodDEI/` and targets Java 8 source compatibility.

## Requirements

- JDK 8 or newer
- Apache Maven
- PostgreSQL

## Set up PostgreSQL

1. Create a database named `Food Del` (or choose another name and set `FOODDEI_DB_URL`).
2. Open the database in pgAdmin and run the repository's `food del schema.sql` script.

The schema script creates the application's tables. It does not drop existing tables; run it against a new database. Running it again against an already initialized database will fail because the tables already exist.

## Configure the application

The database URL defaults to `jdbc:postgresql://localhost:5432/Food%20Del`, and the database user defaults to `postgres`. Set the database password in the environment variable `FOODDEI_DB_PASSWORD`. You can optionally set `FOODDEI_DB_URL` and `FOODDEI_DB_USER` to use different connection settings.

For email notifications, set `FOODDEI_SMTP_USERNAME` and `FOODDEI_SMTP_PASSWORD` to SMTP credentials. Email is optional; in-app notifications continue to work when these variables are not set.

On Windows Command Prompt, set variables for the current terminal session like this:

```cmd
set "FOODDEI_DB_USER=postgres"
set "FOODDEI_DB_PASSWORD=your_database_password"
set "FOODDEI_SMTP_USERNAME=your_smtp_account"
set "FOODDEI_SMTP_PASSWORD=your_smtp_app_password"
```

In Eclipse, open **Run → Run Configurations…**, select the `Main` Java Application configuration, then add the needed values under the **Environment** tab. To run tests from Eclipse, add the database variables to the selected **JUnit** configuration there as well. Keep real credentials out of source files and Git.

## Build and test

From the repository root:

```cmd
mvn -f FoodDEI/pom.xml test
mvn -f FoodDEI/pom.xml verify
```

The tests use PostgreSQL and need the database connection environment variables configured. `verify` also generates the JaCoCo report and checks the configured coverage threshold.

## Run the application

In Eclipse, import `FoodDEI/pom.xml` as an existing Maven project. Open `src/main/java/Main.java` and select **Run As → Java Application**.
