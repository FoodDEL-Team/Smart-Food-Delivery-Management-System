import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DBConnection {

    public static Connection connect() throws SQLException {
        String url = "jdbc:postgresql://localhost:5432/Food%20Del";
        String user = "karim";
        String password = "123123123";

        return DriverManager.getConnection(url, user, password);
    }
}