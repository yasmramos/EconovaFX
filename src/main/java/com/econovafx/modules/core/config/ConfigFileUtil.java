package com.econovafx.modules.core.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

/**
 * Utility to persist external application properties in the user's home
 * directory (e.g., ~/.econovafx/econovafx.properties).
 */
public final class ConfigFileUtil {

    private static final Logger logger = LoggerFactory.getLogger(ConfigFileUtil.class);

    private ConfigFileUtil() {
    }

    public static Path getDefaultConfigDir() {
        String userHome = System.getProperty("user.home");
        return Path.of(userHome, ".econovafx");
    }

    public static Path getDefaultConfigFile() {
        return getDefaultConfigDir().resolve("econovafx.properties");
    }

    public static Path ensureConfigDir() throws IOException {
        Path dir = getDefaultConfigDir();
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
            logger.info("Created config directory {}", dir);
        }
        return dir;
    }

    /**
     * Writes the properties into the external configuration file, merging them with
     * what is already there.
     *
     * <p>It used to replace the file, so saving the database assistant dropped every
     * other key an operator had put in it.
     *
     * @param props the properties to write
     * @return the file written
     * @throws IOException when the file cannot be read or written
     */
    public static Path saveProperties(Properties props) throws IOException {
        Path dir = ensureConfigDir();
        Path file = dir.resolve("econovafx.properties");
        Properties merged = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                merged.load(in);
            }
        }
        merged.putAll(props);
        try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            merged.store(out, "EconovaFX external configuration (created by setup assistant)");
        }
        logger.info("Saved external properties to {}", file);
        return file;
    }
}
