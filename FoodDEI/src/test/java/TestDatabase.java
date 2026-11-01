import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.UUID;

// Every test runs in its own schema, using the real project tables and updates.
public class TestDatabase implements AutoCloseable {
    private final String schema = "fooddei_test_" + UUID.randomUUID().toString().replace("-", "");

    public TestDatabase() throws Exception {
        try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
            s.execute("CREATE SCHEMA " + schema);
        }
        try {
            String sql = read(Paths.get("../food del schema.sql"));
            // Do not run the DROP TABLE statement from the setup file.
            execute(sql.substring(sql.indexOf("CREATE TABLE users")));
            migrate();
        } catch (Exception ex) {
            close();
            throw ex;
        }
    }

    public Connection open() throws SQLException {
        Connection c = DBConnection.connect();
        try (Statement s = c.createStatement()) { s.execute("SET search_path TO " + schema); }
        catch (SQLException ex) { c.close(); throw ex; }
        return c;
    }

    public void migrate() throws Exception {
        for (String file : new String[] { "002_sprint3.sql", "003_sprint4.sql", "004_sprint5_order_types.sql",
                "005_sprint5_type_rules.sql", "006_enable_driver_accounts.sql" }) {
            execute(read(Paths.get("database-migrations", file)));
        }
    }

    public void execute(String sql) throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement()) { s.execute(sql); }
    }

    public int scalar(String sql) throws SQLException {
        try (Connection c = open(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            r.next(); return r.getInt(1);
        }
    }

    private static String read(Path path) throws Exception {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    public void close() throws SQLException {
        try (Connection c = DBConnection.connect(); Statement s = c.createStatement()) {
            s.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }
}
