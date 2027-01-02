package com.econovafx.modules.core.config;

import com.econovafx.modules.core.model.Company;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.ebean.DB;
import io.ebean.Database;
import io.ebean.DatabaseBuilder;
import io.ebean.config.ClassLoadConfig;
import io.ebean.config.CurrentTenantProvider;
import io.ebean.config.TenantDataSourceProvider;
import io.ebean.config.TenantMode;
import io.ebean.config.dbplatform.DatabasePlatform;
import io.ebean.migration.MigrationConfig;
import io.ebean.migration.MigrationRunner;
import io.ebean.platform.h2.H2Platform;
import io.ebean.platform.postgres.PostgresPlatform;
import jakarta.inject.Singleton;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Database configuration with native Ebean multi-tenancy.
 *
 * <p>Two Ebean servers are built:
 * <ul>
 *   <li>the <em>master</em> server, over the system database, which holds the
 *       companies and the users;</li>
 *   <li>the <em>tenant</em> server, built with {@link TenantMode#DB}, which
 *       routes every query to the DataSource of the company in
 *       {@link TenantContext}.</li>
 * </ul>
 *
 * <p>Tenant routing needs an answer even before a company is selected (startup
 * seeding, login). {@link #MASTER_TENANT_ID} is the sentinel tenant id that maps
 * to the master DataSource, so work done without a company keeps running against
 * the system database instead of failing.
 */
@Singleton
public class DatabaseConfig {

    private static final Logger logger = LoggerFactory.getLogger(DatabaseConfig.class);

    /** Tenant id used when no company is selected; it routes to the master database. */
    public static final Long MASTER_TENANT_ID = 0L;

    // Master database: companies and users.
    // volatile + init lock: initializeMaster()/initializeMultiTenant() can be
    // reached from the splash worker thread AND the JavaFX Application Thread
    // (via DatabaseFactory when the Database bean is resolved).
    private static volatile Database masterDatabase;

    // Tenant-aware server, built with TenantMode.DB
    private static volatile Database tenantDatabase;

    // Master DataSource; also the DataSource of the sentinel tenant
    private static volatile DataSource masterDataSource;

    // Guards one-time initialization of masterDatabase / tenantDatabase
    private static final Object INIT_LOCK = new Object();

    // One pool per company, created on first use
    private static final Map<Long, DataSource> tenantDataSources = new ConcurrentHashMap<>();

    // Serializes the creation of one tenant's pool without holding the map lock
    private static final Map<Long, Object> tenantLocks = new ConcurrentHashMap<>();

    // Observed by tests
    public static boolean closeTenantDataSourceCalled = false;
    public static Long lastClosedTenantId = null;

    // Test seam: lets a test drive the routing against in-memory databases
    private static volatile DataSource masterDataSourceOverride;
    private static volatile Function<Company, DataSource> tenantDataSourceFactory;
    private static volatile boolean routingClaimsDefault = true;

    /**
     * Replaces the DataSources the configuration opens, so tenant routing can be
     * exercised without touching the file system.
     *
     * <p>The routing server does not claim the Ebean default in this mode: a test
     * JVM already has one (see TestDatabaseExtension), and a server that claims
     * the slot hands it back on shutdown, which leaves every later
     * {@code @Transactional} call without a default.
     */
    static void useDataSourcesForTesting(DataSource master,
                                         Function<Company, DataSource> tenantFactory) {
        masterDataSourceOverride = master;
        tenantDataSourceFactory = tenantFactory;
        routingClaimsDefault = false;
    }

    static void clearDataSourcesForTesting() {
        masterDataSourceOverride = null;
        tenantDataSourceFactory = null;
        routingClaimsDefault = true;
    }

    public DatabaseConfig() {
        this.initialize();
    }

    /**
     * Builds the master database and the tenant-aware Ebean server.
     */
    public static void initialize() {
        initializeMaster();
        initializeMultiTenant();
    }

    /**
     * Opens the master database exactly once per JVM.
     *
     * <p>This MUST be idempotent. It used to be called unconditionally on every
     * resolution of the {@code Database} bean (see DatabaseFactory), which built a
     * second/third Ebean Database over the same H2 file while the earlier one was
     * still serving connections. With {@code AUTO_SERVER=TRUE} on the URL, H2 gives
     * each in-JVM open its own database instance, so everything the seeder wrote
     * through the first instance became invisible: startup logged "No companies
     * found" right after seeding, and login then failed with "user not found".
     */
    public static void initializeMaster() {
        if (masterDatabase != null) {
            logger.debug("Master database already initialized, reusing existing instance");
            return;
        }
        synchronized (INIT_LOCK) {
            if (masterDatabase != null) {
                logger.debug("Master database already initialized, reusing existing instance");
                return;
            }
            openMaster();
        }
    }

    private static void openMaster() {
        try {
            logger.info("Opening master {} connection: {}", AppConfig.DB_TYPE, AppConfig.MASTER_DB_URL);

            // Create HikariCP DataSource
            HikariConfig hikariConfig = new HikariConfig();
            hikariConfig.setJdbcUrl(AppConfig.MASTER_DB_URL);
            hikariConfig.setDriverClassName(AppConfig.MASTER_DB_DRIVER);
            hikariConfig.setUsername(AppConfig.MASTER_DB_USERNAME);
            hikariConfig.setPassword(AppConfig.MASTER_DB_PASSWORD);
            hikariConfig.setMinimumIdle(1);
            hikariConfig.setMaximumPoolSize(10);
            hikariConfig.setPoolName("master");

            DataSource dataSource = masterDataSourceOverride != null
                    ? masterDataSourceOverride
                    : new HikariDataSource(hikariConfig);

            boolean schemaEmpty = isSchemaEmpty(dataSource);
            boolean generateDdl = schemaEmpty && AppConfig.EBEAN_DDL_GENERATE;
            boolean runDdl = schemaEmpty && AppConfig.EBEAN_DDL_RUN;
            if (!schemaEmpty) {
                logger.info("Existing master schema detected; skipping Ebean DDL to preserve data");
            }

            // The master server never claims the Ebean default slot: the
            // tenant-aware server does (see openMultiTenant). Ebean's
            // @Transactional support starts its transaction on DB.getDefault(),
            // so the default has to be the server the application actually
            // queries, not this one.
            Database masterDb = buildMasterServer(dataSource, generateDdl, runDdl);
            masterDataSource = dataSource;
            masterDatabase = masterDb;
            logger.info("Master database initialized successfully with platform: {}", AppConfig.DB_TYPE);

            // Run migrations for master database if enabled (disabled when using DDL Generation)
            if (AppConfig.EBEAN_MIGRATION_RUN && !AppConfig.EBEAN_DDL_GENERATE) {
                runMasterMigrations(dataSource);
            }
        } catch (Exception e) {
            logger.error("CRITICAL: Failed to initialize master database. Check your database configuration (driver: {}, url: {})",
                AppConfig.MASTER_DB_DRIVER, AppConfig.MASTER_DB_URL, e);
            throw new RuntimeException("Failed to initialize master database: " + e.getMessage(), e);
        }
    }

    private static Database buildMasterServer(DataSource dataSource, boolean generateDdl,
                                              boolean runDdl) {
        return Database.builder()
                .name("master")
                .dataSource(dataSource)
                .classLoadConfig(new ClassLoadConfig(Thread.currentThread().getContextClassLoader()))
                .ddlGenerate(generateDdl)
                .ddlRun(runDdl)
                .databasePlatform(selectDatabasePlatform(AppConfig.DB_TYPE))
                .defaultDatabase(false)
                .build();
    }

    /**
     * Returns true when the database has no user tables.
     *
     * <p>Ebean's "create all" DDL is a drop-create script. It must only run
     * against an empty schema: running it on an existing database deletes every
     * row. This guard creates the schema on a brand-new database while keeping
     * application data across restarts.
     */
    static boolean isSchemaEmpty(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet tables = metaData.getTables(null, null, "%", null)) {
                while (tables.next()) {
                    if (!isSystemSchema(tables.getString("TABLE_SCHEM"))) {
                        return false;
                    }
                }
            }
            return true;
        } catch (SQLException e) {
            throw new RuntimeException("Failed to inspect the database schema", e);
        }
    }

    private static boolean isSystemSchema(String schema) {
        if (schema == null) {
            return false;
        }
        String normalized = schema.toLowerCase(Locale.ROOT);
        return normalized.equals("information_schema")
                || normalized.equals("pg_catalog")
                || normalized.startsWith("pg_toast")
                || normalized.startsWith("pg_temp");
    }

    /**
     * Runs database migrations for the master database.
     * @param dataSource The DataSource for the master database
     */
    private static void runMasterMigrations(DataSource dataSource) {
        try {
            MigrationConfig migrationConfig = new MigrationConfig();
            migrationConfig.setMigrationPath("dbmigration/master");
            migrationConfig.setDbUrl(AppConfig.MASTER_DB_URL);
            migrationConfig.setDbUsername(AppConfig.MASTER_DB_USERNAME);
            migrationConfig.setDbPassword(AppConfig.MASTER_DB_PASSWORD);
            migrationConfig.setDbDriver(AppConfig.MASTER_DB_DRIVER);

            MigrationRunner runner = new MigrationRunner(migrationConfig);
            runner.run(dataSource);

            logger.info("Master database migrations executed successfully");
        } catch (Exception e) {
            logger.error("Failed to execute master database migrations", e);
            throw new RuntimeException("Master database migration failed", e);
        }
    }

    /**
     * Selects the appropriate database platform based on configuration.
     * @param dbType The database type ("h2" or "postgres")
     * @return The appropriate DatabasePlatform instance
     */
    private static DatabasePlatform selectDatabasePlatform(String dbType) {
        if (AppConfig.isPostgresType(dbType)) {
            logger.info("Using PostgreSQL database platform");
            return new PostgresPlatform();
        } else {
            logger.info("Using H2 database platform");
            return new H2Platform();
        }
    }

    /**
     * Builds the native multi-tenant Ebean database exactly once per JVM, for the
     * same reason as {@link #initializeMaster()} — see that javadoc.
     */
    public static void initializeMultiTenant() {
        if (tenantDatabase != null) {
            logger.debug("Multi-tenant database already initialized, reusing existing instance");
            return;
        }
        synchronized (INIT_LOCK) {
            if (tenantDatabase != null) {
                logger.debug("Multi-tenant database already initialized, reusing existing instance");
                return;
            }
            openMultiTenant();
        }
    }

    private static void openMultiTenant() {
        try {
            // CurrentTenantProvider: the company in context, or the sentinel that
            // routes to the master database when no company is selected.
            CurrentTenantProvider tenantProvider = () -> {
                Long tenantId = TenantContext.getCurrentTenantId();
                return tenantId != null ? tenantId : MASTER_TENANT_ID;
            };

            // TenantDataSourceProvider: the DataSource of the given tenant
            TenantDataSourceProvider dataSourceProvider = tenantId -> {
                Long companyId = (Long) tenantId;
                if (MASTER_TENANT_ID.equals(companyId)) {
                    return getMasterDataSource();
                }
                return getOrCreateDataSource(companyId);
            };

            DatabaseBuilder builder = Database.builder();
            builder.name("econova-multi-tenant")
                    .register(true)
                    .tenantMode(TenantMode.DB)
                    .currentTenantProvider(tenantProvider)
                    .tenantDataSourceProvider(dataSourceProvider)
                    .databasePlatform(selectDatabasePlatform(AppConfig.DB_TYPE))
                    .classLoadConfig(new ClassLoadConfig(Thread.currentThread().getContextClassLoader()))
                    // Every tenant database gets its own schema when its pool is
                    // opened (see createTenantSchema). Ebean cannot run DDL for
                    // databases it has not been told about yet, and the create-all
                    // script is drop-create, so running it here would hit the
                    // master database.
                    .ddlGenerate(false)
                    .ddlRun(false);

            // defaultDatabase(false) is explicit: a server built without it can
            // still be registered as the default and then fails the build when
            // another one already owns the slot (a test JVM, see the seam above).
            tenantDatabase = routingClaimsDefault
                    ? buildRoutingServer(builder)
                    : builder.defaultDatabase(false).build();

            logger.info("Multi-tenant database initialized successfully with TenantMode.DB and platform: {}", AppConfig.DB_TYPE);

        } catch (Exception e) {
            logger.error("CRITICAL: Failed to initialize multi-tenant database", e);
            throw new RuntimeException("Multi-tenant database initialization failed: " + e.getMessage(), e);
        }
    }

    /**
     * Builds the routing server, as the Ebean default when the slot is free.
     *
     * <p>The slot is checked up front instead of letting the build fail: Ebean
     * registers the server before it rejects the default claim, and the discarded
     * attempt leaves the registry without a default, which breaks every later
     * {@code @Transactional} call.
     */
    private static Database buildRoutingServer(DatabaseBuilder builder) {
        if (defaultServerExists()) {
            logger.info("An Ebean default server is already registered; "
                    + "the tenant-aware server will not claim it");
            return builder.defaultDatabase(false).build();
        }
        return builder.defaultDatabase(true).build();
    }

    private static boolean defaultServerExists() {
        try {
            DB.getDefault();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static DataSource getMasterDataSource() {
        if (masterDataSource == null) {
            initializeMaster();
        }
        return masterDataSource;
    }

    /**
     * Returns the DataSource of a company, creating its pool and schema on first use.
     *
     * @param companyId company id
     * @return DataSource configurado para el tenant
     */
    private static DataSource getOrCreateDataSource(Long companyId) {
        DataSource existing = tenantDataSources.get(companyId);
        if (existing != null) {
            return existing;
        }
        Object lock = tenantLocks.computeIfAbsent(companyId, id -> new Object());
        synchronized (lock) {
            existing = tenantDataSources.get(companyId);
            if (existing != null) {
                return existing;
            }
            Company company = getCompanyById(companyId);
            if (company == null) {
                throw new IllegalStateException("Company not found for ID: " + companyId);
            }
            DataSource dataSource = openTenantDataSource(company);
            try {
                if (isSchemaEmpty(dataSource)) {
                    createTenantSchema(dataSource, company);
                } else {
                    logger.info("Existing schema detected for tenant {}; keeping its data", company.getCode());
                }
                if (AppConfig.EBEAN_MIGRATION_RUN && !AppConfig.EBEAN_DDL_GENERATE) {
                    runTenantMigrations(dataSource, company.getCode());
                }
            } catch (RuntimeException e) {
                closeQuietly(dataSource);
                throw e;
            }
            tenantDataSources.put(companyId, dataSource);
            return dataSource;
        }
    }

    /**
     * Builds the database URL of a company for the configured platform.
     *
     * <p>One method, used both when the company row is written and when its pool is
     * opened, because the two used to disagree: the row always got an H2 URL and
     * the pool then trusted it, so a PostgreSQL installation stored all of its
     * accounting data in local H2 files.
     *
     * @param companyCode the company code
     * @return the JDBC URL of that company's database
     */
    public static String tenantUrl(String companyCode) {
        return tenantUrl(AppConfig.DB_TYPE, companyCode);
    }

    static String tenantUrl(String dbType, String companyCode) {
        String code = companyCode == null ? "" : companyCode;
        if (AppConfig.isPostgresType(dbType)) {
            return String.format("jdbc:postgresql://%s:%d/%s_%s?sslmode=%s",
                    AppConfig.POSTGRES_HOST,
                    AppConfig.POSTGRES_PORT,
                    AppConfig.POSTGRES_DATABASE,
                    code.toLowerCase(java.util.Locale.ROOT),
                    AppConfig.POSTGRES_SSLMODE);
        }
        return "jdbc:h2:./db/tenants/econova_" + code.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * A stored URL that names H2 on a PostgreSQL installation is stale: it was
     * written by the code that derived every company URL as H2 regardless of the
     * configured platform. Trusting it would keep a company's data in a local file
     * while the rest of the system runs on PostgreSQL.
     */
    /**
     * The URL a company will actually be opened with: the stored one unless it
     * contradicts the configured platform, in which case the derived one.
     *
     * <p>The companies screen shows this, so it cannot display an H2 path for a
     * company whose data the application keeps in PostgreSQL.
     *
     * @param storedUrl the URL stored in the company row
     * @param companyCode the company code
     * @return the URL in use
     */
    public static String effectiveTenantUrl(String storedUrl, String companyCode) {
        if (storedUrl == null || storedUrl.isEmpty()
                || contradictsPlatform(storedUrl, AppConfig.DB_TYPE)) {
            return tenantUrl(companyCode);
        }
        return storedUrl;
    }

    static boolean contradictsPlatform(String url, String dbType) {
        return url != null && url.startsWith("jdbc:h2:") && AppConfig.isPostgresType(dbType);
    }

    private static DataSource openTenantDataSource(Company company) {
        if (tenantDataSourceFactory != null) {
            return tenantDataSourceFactory.apply(company);
        }
        logger.info("Creating DataSource for tenant: {} ({})", company.getName(), company.getCode());

        String dbType = AppConfig.DB_TYPE;
        String driver;
        String url;

        if (contradictsPlatform(company.getDatabaseUrl(), dbType)) {
            logger.warn("Company {} stores the H2 URL {} but this installation runs on {}; "
                            + "using the platform URL instead",
                    company.getCode(), company.getDatabaseUrl(), AppConfig.DB_TYPE);
        }

        // If company has explicit database URL, use it; otherwise build from config
        if (company.getDatabaseUrl() != null && !company.getDatabaseUrl().isEmpty()
                && !contradictsPlatform(company.getDatabaseUrl(), dbType)) {
            url = company.getDatabaseUrl();
            // Infer driver from URL if not explicitly set
            if (url.startsWith("jdbc:postgresql:")) {
                driver = "org.postgresql.Driver";
            } else if (url.startsWith("jdbc:h2:")) {
                driver = "org.h2.Driver";
            } else {
                driver = company.getDatabaseDriver() != null
                        ? company.getDatabaseDriver()
                        : (dbType.equals("postgres") ? "org.postgresql.Driver" : "org.h2.Driver");
            }
        } else if (AppConfig.isPostgresType(dbType)) {
            driver = "org.postgresql.Driver";
            // One PostgreSQL database per company: TenantMode.DB has no tenant_id
            // discriminator column.
            url = tenantUrl(dbType, company.getCode());
        } else {
            driver = "org.h2.Driver";
            // AUTO_SERVER stays off: it makes the single-process desktop app hang.
            url = String.format("jdbc:h2:./db/tenant-%s;DB_CLOSE_DELAY=-1", company.getCode());
        }

        String username;
        String password;
        if (company.getDatabaseUser() != null && !company.getDatabaseUser().isEmpty()) {
            username = company.getDatabaseUser();
            // Use company password if available, otherwise use config default
            password = company.getDatabasePassword() != null && !company.getDatabasePassword().isEmpty()
                    ? company.getDatabasePassword()
                    : (driver.contains("postgresql") ? AppConfig.POSTGRES_PASSWORD : "");
        } else {
            username = driver.contains("postgresql") ? AppConfig.POSTGRES_USERNAME : "sa";
            password = driver.contains("postgresql") ? AppConfig.POSTGRES_PASSWORD : "";
        }

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(url);
        hikariConfig.setDriverClassName(driver);
        hikariConfig.setUsername(username);
        hikariConfig.setPassword(password);
        hikariConfig.setMinimumIdle(1);
        hikariConfig.setMaximumPoolSize(10);
        hikariConfig.setPoolName("econova-tenant-" + company.getCode());

        HikariDataSource dataSource = new HikariDataSource(hikariConfig);
        logger.info("DataSource created successfully for: {} with driver: {}", company.getCode(), driver);
        return dataSource;
    }

    /**
     * Creates every entity table in a brand-new tenant database.
     *
     * <p>The tenant server cannot do this itself: at build time it knows no
     * tenant, and the create-all script is drop-create, so pointing it at the
     * master DataSource would delete the system data. A throwaway Ebean server
     * over the tenant DataSource generates the schema instead.
     */
    private static void createTenantSchema(DataSource dataSource, Company company) {
        logger.info("Creating schema for tenant: {}", company.getCode());
        Database ddlDatabase = Database.builder()
                .name("econova-ddl-" + company.getCode())
                .register(false)
                .dataSource(dataSource)
                .classLoadConfig(new ClassLoadConfig(Thread.currentThread().getContextClassLoader()))
                .databasePlatform(selectDatabasePlatform(AppConfig.DB_TYPE))
                .ddlGenerate(true)
                .ddlRun(true)
                .build();
        try {
            logger.info("Schema created for tenant: {}", company.getCode());
        } finally {
            // The pool belongs to this class, so shutting the throwaway server
            // down must not take the DataSource with it.
            ddlDatabase.shutdown();
        }
    }

    /**
     * Runs database migrations for a tenant database.
     * @param dataSource The DataSource for the tenant database
     * @param companyCode The company code used to identify migration path
     */
    private static void runTenantMigrations(DataSource dataSource, String companyCode) {
        try {
            MigrationConfig migrationConfig = new MigrationConfig();
            migrationConfig.setMigrationPath("dbmigration/tenant");

            // Extract connection info from DataSource using metadata
            try (Connection conn = dataSource.getConnection()) {
                DatabaseMetaData meta = conn.getMetaData();
                migrationConfig.setDbUrl(meta.getURL());
                migrationConfig.setDbUsername(meta.getUserName());

                // Infer driver from URL
                String url = meta.getURL();
                if (url.startsWith("jdbc:postgresql:")) {
                    migrationConfig.setDbDriver("org.postgresql.Driver");
                } else if (url.startsWith("jdbc:h2:")) {
                    migrationConfig.setDbDriver("org.h2.Driver");
                }
            }

            MigrationRunner runner = new MigrationRunner(migrationConfig);
            runner.run(dataSource);

            logger.info("Tenant database migrations executed successfully for: {}", companyCode);
        } catch (Exception e) {
            logger.error("Failed to execute tenant database migrations for {}", companyCode, e);
            throw new RuntimeException("Tenant database migration failed for " + companyCode, e);
        }
    }

    /**
     * Reads a company from the master database.
     *
     * @param companyId company id
     * @return La empresa o null si no existe
     */
    private static Company getCompanyById(Long companyId) {
        return getMasterDatabase().find(Company.class, companyId);
    }

    /**
     * Switches the calling thread to the given company. Ebean then resolves its
     * DataSource through the {@link TenantDataSourceProvider}.
     *
     * @param company La empresa a establecer como tenant activo
     */
    public static void switchToTenant(Company company) {
        TenantContext.setCurrentTenant(company);
        logger.debug("Switched to tenant: {} ({})", company.getCode(), company.getId());
    }

    /**
     * Returns the master database (companies and users).
     *
     * @return La base de datos maestra
     */
    public static Database getMasterDatabase() {
        if (masterDatabase == null) {
            initializeMaster();
        }
        return masterDatabase;
    }

    /**
     * Returns the tenant-aware database. Queries reach the active company's
     * database, or the master one when no company is selected.
     *
     * @return La base de datos multi-tenant
     */
    public static Database getTenantDatabase() {
        if (tenantDatabase == null) {
            initializeMultiTenant();
        }
        return tenantDatabase;
    }

    /**
     * Returns the DataSource of a company, creating it (and its schema) when it
     * does not exist yet.
     *
     * @param companyId company id
     * @return the DataSource of the company
     */
    public static DataSource getTenantDataSource(Long companyId) {
        return getOrCreateDataSource(companyId);
    }

    /**
     * The server repositories must use: the tenant-aware server once it is
     * available, otherwise the master database.
     *
     * @return the routing database
     */
    public static Database getServer() {
        if (tenantDatabase != null) {
            return tenantDatabase;
        }
        return getMasterDatabase();
    }

    /**
     * Closes the DataSource of one company.
     *
     * @param companyId company id
     */
    public static void closeTenantDataSource(Long companyId) {
        DataSource dataSource = tenantDataSources.remove(companyId);
        tenantLocks.remove(companyId);
        if (dataSource instanceof HikariDataSource hikari) {
            hikari.close();
            logger.info("DataSource closed for company ID: {}", companyId);
        }
        // Para testing
        closeTenantDataSourceCalled = true;
        lastClosedTenantId = companyId;
    }

    private static void closeQuietly(DataSource dataSource) {
        if (dataSource instanceof HikariDataSource hikari) {
            hikari.close();
        }
    }

    /**
     * Closes every database connection and pool.
     */
    public static void shutdown() {
        synchronized (INIT_LOCK) {
            // Cerrar base de datos multi-tenant
            if (tenantDatabase != null) {
                tenantDatabase.shutdown();
                tenantDatabase = null;
                logger.info("Multi-tenant database shutdown complete");
            }

            // Cerrar base de datos maestra
            if (masterDatabase != null) {
                masterDatabase.shutdown();
                masterDatabase = null;
                logger.info("Master database shutdown complete");
            }

            // Close the tenant pools: Ebean does not own a DataSource it was
            // given, so clearing the cache used to leak every tenant pool.
            tenantDataSources.values().forEach(DatabaseConfig::closeQuietly);
            tenantDataSources.clear();
            tenantLocks.clear();

            if (masterDataSource instanceof HikariDataSource hikari) {
                hikari.close();
            }
            masterDataSource = null;

            logger.info("All databases and DataSources shutdown complete");
        }
    }
}
