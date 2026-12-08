package ke.pos.db;

import ke.pos.dao.DaoException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * Database connection settings. {@link #load()} reads {@code db.properties} from the classpath, or from
 * the file named by the {@code pos.db.config} system property.
 */
public final class DbConfig {
    private final String url;
    private final String user;
    private final String password;

    private DbConfig(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    /** Creates a configuration programmatically (used by the demo and tests). */
    public static DbConfig of(String url, String user, String password, String driverClass) {
        loadDriver(driverClass);
        return new DbConfig(url, user, password);
    }

    /** Loads settings from {@code db.properties}. */
    public static DbConfig load() {
        String override = System.getProperty("pos.db.config");
        Properties p = new Properties();
        try (InputStream in = override != null
                ? Files.newInputStream(Path.of(override))
                : DbConfig.class.getResourceAsStream("/db.properties")) {
            if (in == null) {
                throw new DaoException("db.properties was not found on the classpath");
            }
            p.load(in);
        } catch (IOException e) {
            throw new DaoException("Cannot read db.properties: " + e.getMessage(), e);
        }
        String url = p.getProperty("db.url");
        if (url == null || url.isBlank()) {
            throw new DaoException("db.properties is missing db.url");
        }
        loadDriver(p.getProperty("db.driver"));
        return new DbConfig(url.trim(), p.getProperty("db.user", "").trim(), p.getProperty("db.password", ""));
    }

    private static void loadDriver(String driverClass) {
        if (driverClass == null || driverClass.isBlank()) {
            return;
        }
        try {
            Class.forName(driverClass.trim());
        } catch (ClassNotFoundException e) {
            throw new DaoException("JDBC driver not found: " + driverClass, e);
        }
    }

    /** Opens a new connection; the caller must close it. */
    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }
}
