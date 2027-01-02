package com.econovafx.modules.core.config;

import io.ebean.Database;
import jakarta.inject.Singleton;

/**
 * The master (system) database: companies, users and the company-access links.
 *
 * <p>Tenant-scoped repositories take a plain {@link Database} bean, which routes
 * every query to the active company's database. Data that lives once for the
 * whole installation must not follow that routing, so the repositories that read
 * it take this type instead.
 */
@Singleton
public final class MasterDatabase {

    public Database get() {
        return DatabaseConfig.getMasterDatabase();
    }
}
