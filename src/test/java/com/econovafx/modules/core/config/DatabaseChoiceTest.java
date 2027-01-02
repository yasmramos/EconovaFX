package com.econovafx.modules.core.config;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The database step of the setup wizard, without the toolkit.
 *
 * <p>{@link DatabaseChoice} is what the wizard and the settings dialog both write,
 * so these are the rules that decide what a fresh installation ends up running on.
 */
class DatabaseChoiceTest {

    @Test
    void theLocalDefaultNeedsNoServer() {
        DatabaseChoice local = DatabaseChoice.h2().validated();

        assertEquals("h2", DatabaseTypes.normalize(local.type()));
        assertEquals(DatabaseChoice.H2_URL, local.url());
        assertEquals("org.h2.Driver", local.driver());
        assertEquals("sa", local.user());
        assertTrue(local.password().isEmpty());
    }

    @Test
    void postgresBuildsItsUrlFromTheServerFields() {
        DatabaseChoice choice = DatabaseChoice.postgres("db.example.cu", "5433", "econova",
                "postgres", "secret", "require").validated();

        assertEquals("jdbc:postgresql://db.example.cu:5433/econova?sslmode=require", choice.url());
        assertEquals("org.postgresql.Driver", choice.driver());
    }

    @Test
    void theServerFieldsAreRequiredAndThePortMustBeAPort() {
        assertThrows(IllegalArgumentException.class, () -> DatabaseChoice
                .postgres("", "5432", "econova", "postgres", "x", "prefer").validated());
        assertThrows(IllegalArgumentException.class, () -> DatabaseChoice
                .postgres("host", "5432", " ", "postgres", "x", "prefer").validated());
        assertThrows(IllegalArgumentException.class, () -> DatabaseChoice
                .postgres("host", "5432", "econova", "", "x", "prefer").validated());
        assertThrows(IllegalArgumentException.class, () -> DatabaseChoice
                .postgres("host", "no-es-un-puerto", "econova", "postgres", "x", "prefer").validated());
        assertThrows(IllegalArgumentException.class, () -> DatabaseChoice
                .postgres("host", "70000", "econova", "postgres", "x", "prefer").validated());
    }

    @Test
    void theWrittenPropertiesSelectTheChosenPlatform() {
        Properties postgres = DatabaseChoice.postgres("db.example.cu", "5432", "econova",
                "postgres", "secret", "prefer").properties();
        assertEquals("postgres", postgres.getProperty("database.type"));
        assertEquals("jdbc:postgresql://db.example.cu:5432/econova?sslmode=prefer",
                postgres.getProperty("database.url"));
        assertEquals(postgres.getProperty("database.url"),
                postgres.getProperty("ebean.datasource.master.url"),
                "the pool and the reported location must be the same URL");
        assertEquals("org.postgresql.Driver", postgres.getProperty("ebean.datasource.master.driver"));
        assertEquals("db.example.cu", postgres.getProperty("database.postgres.host"));
        assertEquals("econova", postgres.getProperty("database.postgres.database"));

        Properties h2 = DatabaseChoice.h2().properties();
        assertEquals("h2", h2.getProperty("database.type"));
        assertEquals(DatabaseChoice.H2_URL, h2.getProperty("database.url"));
        assertEquals("org.h2.Driver", h2.getProperty("ebean.datasource.master.driver"));
        assertTrue(h2.getProperty("database.postgres.host") == null,
                "an H2 installation must not carry PostgreSQL keys");
    }

    @Test
    void aTidiedChoiceIsWhatIsReturned() {
        DatabaseChoice tidy = DatabaseChoice.postgres("  host  ", " 5432 ", " econova ",
                " postgres ", null, null).validated();

        assertEquals("host", tidy.host());
        assertEquals("5432", tidy.port());
        assertEquals("econova", tidy.database());
        assertEquals("postgres", tidy.user());
        assertEquals("", tidy.password(), "a missing password is written as empty, never null");
        assertEquals(DatabaseChoice.DEFAULT_SSL_MODE, tidy.sslMode());
    }

    @Test
    void theDescriptionNeverContainsThePassword() {
        DatabaseChoice choice = DatabaseChoice.postgres("db.example.cu", "5432", "econova",
                "postgres", "super-secreto", "prefer");

        assertTrue(choice.description().contains("db.example.cu"));
        assertTrue(!choice.description().contains("super-secreto"),
                "the summary is on screen and must not leak the password");
    }
}
