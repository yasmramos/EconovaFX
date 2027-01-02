package com.econovafx.modules.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Applies a {@link DatabaseChoice}: proves the connection works, writes the external
 * configuration and points Avaje Config at it.
 */
public final class DatabaseSetupSupport {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseSetupSupport.class);

    private DatabaseSetupSupport() {
    }

    /**
     * Opens and closes a connection, to fail before the configuration is saved
     * rather than on the next start.
     *
     * @param choice the database to reach
     * @throws SQLException when the connection cannot be opened
     */
    public static void testConnection(DatabaseChoice choice) throws SQLException {
        DatabaseChoice clean = choice.validated();
        try (Connection connection = DriverManager.getConnection(clean.url(), clean.user(), clean.password())) {
            logger.info("Connection test succeeded for {} ({})", clean.type(), clean.url());
        }
    }

    /**
     * Tests the connection, then writes and activates the configuration.
     *
     * @param choice the database to use
     * @return the external file that was written
     * @throws SQLException when the database cannot be reached
     * @throws IOException  when the file cannot be written
     */
    public static Path save(DatabaseChoice choice) throws SQLException, IOException {
        DatabaseChoice clean = choice.validated();
        testConnection(clean);
        Path file = ConfigFileUtil.saveProperties(clean.properties());
        activate(file);
        logger.info("Database configuration saved to {}", file);
        return file;
    }

    /**
     * Makes {@code file} the configuration Avaje Config loads.
     *
     * <p>Must run before {@link AppConfig} is first touched: it reads the values in
     * its static initialiser, so a later switch is ignored for the rest of the run.
     *
     * @param file the external properties file
     */
    public static void activate(Path file) {
        if (file == null) {
            return;
        }
        System.setProperty("config.file", file.toAbsolutePath().toString());
    }
}
