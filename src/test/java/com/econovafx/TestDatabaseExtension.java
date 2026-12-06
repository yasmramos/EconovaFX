package com.econovafx;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.ebean.DB;
import io.ebean.Database;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Registers one in-memory H2 database as the default Ebean database for the
 * test JVM. Ebean 19 no longer creates a default database lazily from the
 * ebean.datasource.* properties, so tests that call DB.getDefault() need it
 * registered before the first test class runs.
 */
public class TestDatabaseExtension implements BeforeAllCallback {

    private static final Object LOCK = new Object();

    @Override
    public void beforeAll(ExtensionContext context) {
        synchronized (LOCK) {
            try {
                DB.getDefault();
                return;
            } catch (RuntimeException e) {
                HikariConfig hikari = new HikariConfig();
                hikari.setJdbcUrl("jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
                hikari.setDriverClassName("org.h2.Driver");
                hikari.setUsername("sa");
                hikari.setPassword("");
                hikari.setPoolName("testdb");

                Database.builder()
                        .name("testdb")
                        .dataSource(new HikariDataSource(hikari))
                        .ddlGenerate(true)
                        .ddlRun(true)
                        .defaultDatabase(true)
                        .build();
            }
        }
    }
}
