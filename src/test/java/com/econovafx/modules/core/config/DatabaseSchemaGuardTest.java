package com.econovafx.modules.core.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.econovafx.TestDatabaseExtension;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith(TestDatabaseExtension.class)
class DatabaseSchemaGuardTest {

    @Test
    void emptyDatabaseIsReportedAsEmpty() {
        try (HikariDataSource dataSource = dataSource()) {
            assertTrue(DatabaseConfig.isSchemaEmpty(dataSource));
        }
    }

    @Test
    void userTableMakesTheSchemaNonEmpty() throws Exception {
        try (HikariDataSource dataSource = dataSource()) {
            try (Connection connection = dataSource.getConnection();
                 Statement statement = connection.createStatement()) {
                statement.execute("CREATE TABLE keep_me (id INT PRIMARY KEY)");
                statement.execute("INSERT INTO keep_me VALUES (1)");
            }
            assertFalse(DatabaseConfig.isSchemaEmpty(dataSource));
        }
    }

    private HikariDataSource dataSource() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:h2:mem:schema-guard-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        config.setDriverClassName("org.h2.Driver");
        config.setUsername("sa");
        config.setPassword("");
        config.setMaximumPoolSize(1);
        return new HikariDataSource(config);
    }
}
