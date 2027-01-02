package com.econovafx.modules.core.config;

import java.util.Locale;

/**
 * The database platforms the application understands, and the canonical names it
 * stores for them.
 *
 * <p>Deliberately free of any other class: the setup wizard has to name a platform
 * before {@link AppConfig} may be loaded, and touching that class would freeze the
 * configuration it read at class-load time - the saved file would then be ignored
 * for the whole run.
 */
public final class DatabaseTypes {

    /** Embedded H2. */
    public static final String H2 = "h2";

    /** PostgreSQL, canonical form. */
    public static final String POSTGRES = "postgres";

    /** The value the type selector shows for PostgreSQL. */
    public static final String POSTGRES_LABEL = "postgresql";

    private DatabaseTypes() {
    }

    /**
     * @param type a configured database type, possibly {@code null}
     * @return true when the type names PostgreSQL
     */
    public static boolean isPostgres(String type) {
        if (type == null) {
            return false;
        }
        String value = type.trim().toLowerCase(Locale.ROOT);
        return value.equals("postgres") || value.equals("postgresql")
                || value.equals("pgsql") || value.equals("pg");
    }

    /**
     * @param type a configured database type, in any accepted spelling
     * @return {@link #POSTGRES} or {@link #H2}, never {@code null}
     */
    public static String normalize(String type) {
        return isPostgres(type) ? POSTGRES : H2;
    }
}
