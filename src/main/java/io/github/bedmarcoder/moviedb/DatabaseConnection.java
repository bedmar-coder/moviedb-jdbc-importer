package io.github.bedmarcoder.moviedb;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

// Single shared connection (singleton). It is only closed from Main, at the end of the program
public class DatabaseConnection {

    // Connection settings file, read from the project root (the working directory)
    private static final Path CONFIG_FILE = Path.of("db.properties");
    private static final String EXAMPLE_FILE = "db.properties.example";

    private static Connection con = null;

    public static Connection getConnection() throws SQLException {
        if (con == null) {
            Properties config = loadConfig();
            Properties pc = new Properties();
            pc.put("user", config.getProperty("db.user"));
            pc.put("password", config.getProperty("db.password"));
            con = DriverManager.getConnection(config.getProperty("db.url"), pc);
        }
        return con;
    }

    public static void close() throws SQLException {
        if (con != null) {
            con.close();
            con = null;
        }
    }

    // Reads db.url, db.user and db.password from db.properties.
    // Fails with a clear message if the file or any of the keys is missing
    private static Properties loadConfig() {
        if (!Files.isRegularFile(CONFIG_FILE)) {
            throw new IllegalStateException("Database configuration not found: "
                    + CONFIG_FILE.toAbsolutePath()
                    + ". Copy " + EXAMPLE_FILE + " to " + CONFIG_FILE
                    + " and fill in your connection details.");
        }
        Properties config = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            config.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + CONFIG_FILE + ": " + e.getMessage(), e);
        }
        for (String key : new String[] {"db.url", "db.user", "db.password"}) {
            if (config.getProperty(key) == null) {
                throw new IllegalStateException("Missing property '" + key + "' in " + CONFIG_FILE
                        + ". See " + EXAMPLE_FILE + " for the expected keys.");
            }
        }
        return config;
    }
}
