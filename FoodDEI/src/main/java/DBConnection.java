import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Opens PostgreSQL connections using environment variables or a local settings file.
 *
 * @since 0.0.1-SNAPSHOT
 */
public class DBConnection {

    /**
     * Opens a PostgreSQL connection for the app or its tests.
     *
     * @return a newly opened connection owned by the caller
     * @throws SQLException if the database settings cannot be read or the connection fails
     */
    public static Connection connect() throws SQLException {
        String url = System.getenv("FOODDEI_DB_URL");
        String user = System.getenv("FOODDEI_DB_USER");
        String password = System.getenv("FOODDEI_DB_PASSWORD");
        if (url == null && user == null && password == null) {
            Path path = Paths.get(".database.properties");
            if (!Files.isRegularFile(path)) {
                path = Paths.get("FoodDEI", ".database.properties");
            }
            if (Files.isRegularFile(path)) {
                Properties settings = new Properties();
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    settings.load(reader);
                } catch (IOException | IllegalArgumentException ex) {
                    throw new SQLException("Could not read the local PostgreSQL settings.", ex);
                }
                url = settings.getProperty("FOODDEI_DB_URL");
                user = settings.getProperty("FOODDEI_DB_USER");
                password = settings.getProperty("FOODDEI_DB_PASSWORD");
            }
        }

        if (url == null || url.trim().isEmpty()) {
            url = "jdbc:postgresql://localhost:5432/Food%20Del";
        }
        if (user == null || user.trim().isEmpty()) {
            user = "postgres";
        }
        if (password == null || password.trim().isEmpty()) {
            throw new SQLException("Set FOODDEI_DB_PASSWORD in the environment or in FoodDEI/.database.properties.");
        }
        return DriverManager.getConnection(url, user, password);
    }
}
