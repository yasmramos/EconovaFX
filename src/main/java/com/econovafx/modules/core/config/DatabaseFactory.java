package com.econovafx.modules.core.config;

import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import io.ebean.Database;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Factory class to provide Database instance for dependency injection
 */
@Factory
public class DatabaseFactory {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseFactory.class);

    @Bean
    public Database database() {
        logger.info("Initializing database for dependency injection...");

        // getMasterDatabase() initializes lazily AND is idempotent. Do NOT call
        // initializeMaster() here unconditionally: this factory runs every time the
        // Database bean is resolved, and re-opening the same H2 URL used to build a
        // second/third Database over the file, orphaning the instance the seeder had
        // already written to (see DatabaseConfig.initializeMaster).
        DatabaseConfig.getMasterDatabase();

        // The tenant server must exist even when the master database has no
        // companies yet: the first-run assistant creates the first company in this
        // process, and its data has to land in that company's database, not in the
        // master one. Building the server opens no tenant pool by itself.
        DatabaseConfig.initializeMultiTenant();

        Database database = DatabaseConfig.getServer();
        logger.info("Database initialized successfully");
        return database;
    }
}
