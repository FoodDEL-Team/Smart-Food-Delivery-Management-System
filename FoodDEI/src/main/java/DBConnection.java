import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens PostgreSQL connections using FOODDEI_DB_URL, FOODDEI_DB_USER and FOODDEI_DB_PASSWORD. The URL and user have defaults; the password is required.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DBConnection {

    /**
     * Opens a PostgreSQL connection using the configured environment values.
     *
     * @return a newly opened connection owned by the caller
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    public static Connection connect() throws SQLException {
        String url = System.getenv("FOODDEI_DB_URL");
        if (url == null || url.trim().isEmpty()) {
            url = "jdbc:postgresql://localhost:5432/Food%20Del";
        }

        String user = System.getenv("FOODDEI_DB_USER");
        if (user == null || user.trim().isEmpty()) {
            user = "postgres";
        }
        String password = requiredEnvironmentVariable("FOODDEI_DB_PASSWORD");
        return DriverManager.getConnection(url, user, password);
    }

    /**
     * Reads a required environment setting and rejects a missing or blank value.
     *
     * @param name display name or supported policy name, as required by this operation
     * @return the nonblank configured value
     * @throws SQLException if a JDBC query, update or connection operation fails
     */
    private static String requiredEnvironmentVariable(String name) throws SQLException {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new SQLException("Missing required environment variable: " + name);
        }
        return value;
    }
}
