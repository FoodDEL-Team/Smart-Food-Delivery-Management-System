import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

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

    private static String requiredEnvironmentVariable(String name) throws SQLException {
        String value = System.getenv(name);
        if (value == null || value.trim().isEmpty()) {
            throw new SQLException("Missing required environment variable: " + name);
        }
        return value;
    }
}
