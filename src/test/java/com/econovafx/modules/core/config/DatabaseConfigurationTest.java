package com.econovafx.modules.core.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins how the configured database type is interpreted.
 *
 * <p>The setup assistant wrote {@code database.type=postgresql} while the platform
 * selection compared against {@code postgres}, so a PostgreSQL installation
 * connected to PostgreSQL and then ran the H2 dialect against it, and every
 * company was created with an H2 URL. One canonical type and one URL builder are
 * what stop that from coming back.
 */
class DatabaseConfigurationTest {

    @Test
    void everySpellingOfPostgresIsRecognized() {
        for (String type : new String[]{"postgres", "postgresql", "PostgreSQL", " postgres ", "pgsql", "pg"}) {
            assertTrue(AppConfig.isPostgresType(type), type);
            assertEquals("postgres", AppConfig.normalizeDatabaseType(type), type);
        }
    }

    @Test
    void anythingElseIsH2() {
        for (String type : new String[]{"h2", "H2", null, "", "mysql"}) {
            assertFalse(AppConfig.isPostgresType(type), String.valueOf(type));
            assertEquals("h2", AppConfig.normalizeDatabaseType(type), String.valueOf(type));
        }
    }

    @Test
    void theRunningTypeIsCanonical() {
        assertTrue(AppConfig.DB_TYPE.equals("h2") || AppConfig.DB_TYPE.equals("postgres"),
                "the type the screens display must be canonical, was " + AppConfig.DB_TYPE);
    }

    @Test
    void aCompanyUrlFollowsTheConfiguredPlatform() {
        String postgres = DatabaseConfig.tenantUrl("postgresql", "ACME");
        assertTrue(postgres.startsWith("jdbc:postgresql://"), postgres);
        assertTrue(postgres.contains("_acme"), "each company needs its own database: " + postgres);
        assertTrue(postgres.contains("sslmode="), postgres);

        assertEquals("jdbc:h2:./db/tenants/econova_acme", DatabaseConfig.tenantUrl("h2", "ACME"),
                "the embedded layout must not move, existing companies point at it");
    }

    @Test
    void aStoredH2UrlIsStaleOnPostgres() {
        assertTrue(DatabaseConfig.contradictsPlatform("jdbc:h2:./db/tenants/econova_acme", "postgresql"));
        assertFalse(DatabaseConfig.contradictsPlatform("jdbc:h2:./db/tenants/econova_acme", "h2"));
        assertFalse(DatabaseConfig.contradictsPlatform("jdbc:postgresql://host/db", "postgres"));
        assertFalse(DatabaseConfig.contradictsPlatform(null, "postgres"));
    }

    @Test
    void savingConfigurationKeepsTheKeysItDoesNotManage() throws IOException {
        String originalHome = System.getProperty("user.home");
        Path home = Files.createTempDirectory("econovafx-config");
        try {
            System.setProperty("user.home", home.toString());
            Path dir = Files.createDirectories(home.resolve(".econovafx"));
            Files.writeString(dir.resolve("econovafx.properties"),
                    "app.name=Custom\nsecurity.login.max.attempts=9\n");

            Properties update = new Properties();
            update.setProperty("database.type", "postgres");
            Path written = ConfigFileUtil.saveProperties(update);

            Properties saved = new Properties();
            try (var in = Files.newInputStream(written)) {
                saved.load(in);
            }
            assertEquals("postgres", saved.getProperty("database.type"));
            assertEquals("Custom", saved.getProperty("app.name"),
                    "saving the database assistant must not drop the other keys");
            assertEquals("9", saved.getProperty("security.login.max.attempts"));
        } finally {
            System.setProperty("user.home", originalHome);
        }
    }
}
