package com.econovafx.modules.core.config;

import java.util.List;
import java.util.Properties;

/**
 * The database the setup assistant was told to use, and the properties that
 * describe it.
 *
 * <p>Holds the validation and the property names so the wizard and the settings
 * dialog write the same file, and so the rules can be tested without the toolkit.
 *
 * @param type     {@code h2} or {@code postgres}
 * @param host     PostgreSQL host, ignored for H2
 * @param port     PostgreSQL port, ignored for H2
 * @param database PostgreSQL database, ignored for H2
 * @param user     user name
 * @param password password, may be blank
 * @param sslMode  PostgreSQL ssl mode, ignored for H2
 */
public record DatabaseChoice(String type, String host, String port, String database,
                             String user, String password, String sslMode) {

    public static final String DEFAULT_HOST = "localhost";
    public static final String DEFAULT_PORT = "5432";
    public static final String DEFAULT_DATABASE = "econovafx_master";
    public static final String DEFAULT_POSTGRES_USER = "postgres";
    public static final String DEFAULT_H2_USER = "sa";
    public static final String DEFAULT_SSL_MODE = "prefer";

    /** Embedded layout, without AUTO_SERVER: it makes the single-process app hang. */
    public static final String H2_URL = "jdbc:h2:./db/master;DB_CLOSE_DELAY=-1";

    public static final List<String> SSL_MODES =
            List.of("disable", "allow", "prefer", "require", "verify-ca", "verify-full");

    /** The embedded default a fresh installation starts on. */
    public static DatabaseChoice h2() {
        return new DatabaseChoice(DatabaseTypes.H2, DEFAULT_HOST, DEFAULT_PORT, DEFAULT_DATABASE,
                DEFAULT_H2_USER, "", DEFAULT_SSL_MODE);
    }

    /**
     * @param host     server host
     * @param port     server port, as typed
     * @param database database name
     * @param user     user name
     * @param password password, may be blank
     * @param sslMode  ssl mode
     * @return the PostgreSQL choice
     */
    public static DatabaseChoice postgres(String host, String port, String database,
                                          String user, String password, String sslMode) {
        return new DatabaseChoice(DatabaseTypes.POSTGRES_LABEL, host, port, database,
                user, password, sslMode);
    }

    /**
     * @return true when this choice names PostgreSQL
     */
    public boolean isPostgres() {
        return DatabaseTypes.isPostgres(type);
    }

    /**
     * @return the JDBC URL of this choice
     */
    public String url() {
        if (!isPostgres()) {
            return H2_URL;
        }
        return String.format("jdbc:postgresql://%s:%s/%s?sslmode=%s", host, port, database, sslMode);
    }

    /**
     * @return the driver class this choice needs
     */
    public String driver() {
        return isPostgres() ? "org.postgresql.Driver" : "org.h2.Driver";
    }

    /**
     * Checks the fields the chosen platform needs.
     *
     * @return this choice, for chaining
     * @throws IllegalArgumentException with a message meant for the user
     */
    public DatabaseChoice validated() {
        if (!isPostgres()) {
            return new DatabaseChoice(DatabaseTypes.H2, DEFAULT_HOST, DEFAULT_PORT, DEFAULT_DATABASE,
                    DEFAULT_H2_USER, "", DEFAULT_SSL_MODE);
        }
        String cleanHost = required(host, "host");
        String cleanDatabase = required(database, "base de datos");
        String cleanUser = required(user, "usuario");
        String cleanPort = required(port, "puerto");
        int number;
        try {
            number = Integer.parseInt(cleanPort);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("El puerto debe ser un número entre 1 y 65535.");
        }
        if (number < 1 || number > 65535) {
            throw new IllegalArgumentException("El puerto debe ser un número entre 1 y 65535.");
        }
        String cleanSsl = sslMode == null || sslMode.isBlank() ? DEFAULT_SSL_MODE : sslMode.trim();
        return new DatabaseChoice(DatabaseTypes.POSTGRES_LABEL, cleanHost, String.valueOf(number),
                cleanDatabase, cleanUser, password == null ? "" : password, cleanSsl);
    }

    /**
     * @return the external properties that select this database
     */
    public Properties properties() {
        DatabaseChoice choice = validated();
        Properties props = new Properties();
        props.setProperty("database.type", DatabaseTypes.normalize(choice.type()));
        props.setProperty("database.url", choice.url());
        props.setProperty("database.username", choice.user());
        props.setProperty("database.password", choice.password());
        if (choice.isPostgres()) {
            props.setProperty("database.postgres.host", choice.host());
            props.setProperty("database.postgres.port", choice.port());
            props.setProperty("database.postgres.database", choice.database());
            props.setProperty("database.postgres.username", choice.user());
            props.setProperty("database.postgres.password", choice.password());
            props.setProperty("database.postgres.sslmode", choice.sslMode());
        }
        props.setProperty("ebean.datasource.master.driver", choice.driver());
        props.setProperty("ebean.datasource.master.url", choice.url());
        props.setProperty("ebean.datasource.master.username", choice.user());
        props.setProperty("ebean.datasource.master.password", choice.password());
        return props;
    }

    /**
     * The line the wizard shows as the summary of this choice.
     *
     * @return a human readable location, without the password
     */
    public String description() {
        return isPostgres() ? url() : H2_URL;
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("El campo " + field + " es obligatorio.");
        }
        return value.trim();
    }
}
